package dev.hivens.toolkit.compose

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.isBackPressed
import androidx.compose.ui.input.pointer.isForwardPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsOwner
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import dev.hivens.clipboard.api.Clipboard
import dev.hivens.platform.api.Modifiers
import dev.hivens.platform.api.Platform
import dev.hivens.platform.api.PlatformEvent
import dev.hivens.platform.api.PlatformKey
import dev.hivens.platform.api.PointerButton
import dev.hivens.toolkit.api.ToolkitRoot
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.jetbrains.skia.Image
import java.util.concurrent.ExecutionException
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.CoroutineContext
import androidx.compose.ui.input.pointer.PointerButton as ComposeButton

/**
 * An interface run as a launcher runs it, without a window: [ComposeToolkit] on a thread standing in for
 * `Platform.main`, drawing into memory.
 *
 * Every call hops to that thread and waits. `Dispatchers.Main` is that thread too while the scene is open, so work a
 * library sends to the main dispatcher runs where the launcher runs it. Input arrives as platform events, the way the
 * pump delivers it.
 *
 * Every scene of the test run shares one such thread, as every window of the launcher shares `Platform.main`. A scene
 * per thread had Compose publish snapshot writes from several threads at once, and a scene left open by one test then
 * made another lose a recomposition for good.
 *
 * In place of `ImageComposeScene`, whose deferred work and main dispatcher are the AWT event thread's.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TestScene(
    width: Int,
    height: Int,
    density: Density = Density(1f),
    private val clipboard: Clipboard? = null,
    content: @Composable () -> Unit = {},
) : AutoCloseable {

    private val loop = SceneLoop.shared
    val platform: LoopPlatform = LoopPlatform(loop)
    private val target = RasterTarget(width, height)
    private val window = FakeWindow(width, height, scale = density.density)
    private var root: ToolkitRoot

    init {
        Dispatchers.setMain(platform.main)
        root = loop.run { open(content) }
    }

    val size: IntSize get() = IntSize(target.width, target.height)

    /**
     * Reads the semantics of every tree on screen, the scene's own and each layer's, on the scene's thread. Nodes are
     * read there or not at all: walked from the test's thread they race the frame that changes them.
     */
    fun <T> semantics(read: (Collection<SemanticsOwner>) -> T): T =
        onSceneThread { read((root as ComposeRoot).semanticsOwners) }

    /** Replaces the content, as a new interface in the same window. */
    fun setContent(content: @Composable () -> Unit) = loop.run {
        root.close()
        root = open(content)
    }

    /** Draws a frame at [nanos] and returns it. The caller closes the image. */
    fun render(nanos: Long = 0L): Image = loop.run {
        platform.taken()
        root.draw(nanos)
        target.snapshot()
    }

    /** True when the interface asked for a frame since the last [render]. */
    fun hasInvalidations(): Boolean = platform.asked()

    /** Delivers [event] as the pump would. */
    fun deliver(event: PlatformEvent) = loop.run { root.deliver(event) }

    /**
     * A pointer event in the shape `ImageComposeScene` took it, delivered as the platform's. [button] defaults to the
     * primary one for a press or a release. [timeMillis] stamps the event, so a gesture's speed does not depend on how
     * fast the machine runs the test. Without it the event is stamped by Compose's clock, as real input is.
     */
    fun sendPointerEvent(
        eventType: PointerEventType,
        position: Offset,
        scrollDelta: Offset = Offset.Zero,
        timeMillis: Long? = null,
        buttons: PointerButtons? = null,
        button: ComposeButton? = null,
    ) {
        val handle = FakeWindow.HANDLE
        val which = button?.let(::platformButton) ?: when {
            buttons == null -> PointerButton.Primary
            buttons.isSecondaryPressed -> PointerButton.Secondary
            buttons.isTertiaryPressed -> PointerButton.Middle
            buttons.isBackPressed -> PointerButton.Back
            buttons.isForwardPressed -> PointerButton.Forward
            else -> PointerButton.Primary
        }
        val event = when (eventType) {
            PointerEventType.Press -> PlatformEvent.PointerButtonChanged(handle, which, true, position.x, position.y)
            PointerEventType.Release -> PlatformEvent.PointerButtonChanged(handle, which, false, position.x, position.y)
            PointerEventType.Scroll -> PlatformEvent.Scrolled(handle, scrollDelta.x, scrollDelta.y, position.x, position.y)
            PointerEventType.Exit -> PlatformEvent.PointerCrossed(handle, inside = false)
            else -> PlatformEvent.PointerMoved(handle, position.x, position.y)
        }
        loop.run {
            val composeRoot = root as ComposeRoot
            composeRoot.eventTime = timeMillis
            try {
                composeRoot.deliver(event)
            } finally {
                composeRoot.eventTime = null
            }
        }
    }

    /** A finger that lands, moves or lifts at [position]. */
    fun touch(eventType: PointerEventType, position: Offset) = loop.run { (root as ComposeRoot).touch(eventType, position) }

    /** A press and a release at [position], with a move there first. */
    fun click(position: Offset, button: ComposeButton? = null) {
        sendPointerEvent(PointerEventType.Move, position)
        sendPointerEvent(PointerEventType.Press, position, button = button)
        sendPointerEvent(PointerEventType.Release, position, button = button)
    }

    /**
     * A Compose key event straight into the scene, and whether anything took it. For a test that models what a host
     * does with a key nothing took. Everything else should go through [press], as the platform delivers keys.
     */
    fun sendKeyEvent(event: KeyEvent): Boolean = loop.run { (root as ComposeRoot).sendKeyEvent(event) }

    /** [key] down or up, as the platform names it. */
    fun key(key: PlatformKey, down: Boolean, modifiers: Modifiers = Modifiers.none) =
        deliver(PlatformEvent.KeyChanged(FakeWindow.HANDLE, key, down, modifiers = modifiers))

    /** A whole press of [key], down and up. */
    fun press(key: PlatformKey, modifiers: Modifiers = Modifiers.none) {
        key(key, down = true, modifiers)
        key(key, down = false, modifiers)
    }

    /** [key] as Compose names it, for a test written against Compose's keys. */
    fun press(key: Key, modifiers: Modifiers = Modifiers.none) = press(platformKey(key), modifiers)

    /** Text typed or committed by an input method. */
    fun type(text: String) = deliver(PlatformEvent.TextCommitted(FakeWindow.HANDLE, text))

    /** Runs [block] on the scene's thread and returns what it returned. */
    fun <T> onSceneThread(block: () -> T): T = loop.run(block)

    override fun close() {
        try {
            loop.run {
                root.close()
                target.close()
            }
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun open(content: @Composable () -> Unit): ToolkitRoot =
        ComposeToolkit(platform, clipboard = clipboard).open(window, target, ComposeUi(content))
}

/**
 * `Dispatchers.Main` on a thread standing in for the platform's, for a test that uses a library's main dispatcher with
 * no [TestScene] open, as the picture loader does. Closing it resets `Dispatchers.Main`.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainOnLoop : AutoCloseable {
    private val loop = SceneLoop()

    init {
        Dispatchers.setMain(LoopPlatform(loop).main)
    }

    override fun close() {
        Dispatchers.resetMain()
        loop.close()
    }
}

/** One thread with a queue, standing in for the platform's thread. */
class SceneLoop : AutoCloseable {
    lateinit var thread: Thread
        private set

    private val queue = Executors.newSingleThreadExecutor { work ->
        Thread(work, "platform-main").also {
            it.isDaemon = true
            thread = it
        }
    }

    init {
        // Started now, so the thread is known before anything asks whether it is on it.
        queue.submit {}.get()
    }

    /** Hands [block] to the loop. Work handed over after [close] is dropped, as a stopped pump runs nothing more. */
    fun post(block: Runnable) {
        try {
            queue.execute(block)
        } catch (_: RejectedExecutionException) {
        }
    }

    /** Runs [block] on the loop and waits, or runs it at once when called from the loop. */
    fun <T> run(block: () -> T): T {
        if (Thread.currentThread() === thread) return block()
        return try {
            queue.submit(block).get(60, TimeUnit.SECONDS)
        } catch (failed: ExecutionException) {
            throw failed.cause ?: failed
        }
    }

    override fun close() {
        queue.shutdownNow()
    }

    companion object {
        /** The thread every [TestScene] runs on. Never closed, it ends with the test JVM. */
        val shared: SceneLoop by lazy { SceneLoop() }
    }
}

/** A platform whose thread is [loop], and which records whether a frame was asked for. */
class LoopPlatform(private val loop: SceneLoop, private val stand: FakePlatform = FakePlatform()) : Platform by stand {

    private val wanted = AtomicBoolean(false)

    override val main: CoroutineDispatcher = object : CoroutineDispatcher() {
        override fun isDispatchNeeded(context: CoroutineContext): Boolean = !onMain()
        override fun dispatch(context: CoroutineContext, block: Runnable) = loop.post(block)
    }

    override fun onMain(): Boolean = Thread.currentThread() === loop.thread

    override fun invalidate() {
        wanted.set(true)
        stand.invalidate()
    }

    /** How many frames were asked for since the scene opened. */
    val invalidations: Int get() = stand.invalidations

    internal fun asked(): Boolean = wanted.get()

    internal fun taken() = wanted.set(false)
}

/**
 * The platform's name for a Compose button. Compose numbers X11's thumb buttons 5 and 6 with no back or forward flag,
 * where SDL reports them as back and forward, so they are delivered as those.
 */
private fun platformButton(button: ComposeButton): PointerButton =
    PointerButton.entries.firstOrNull { composeButton(it) == button }
        ?: when (button) {
            ComposeButton(X11_BACK) -> PointerButton.Back
            ComposeButton(X11_FORWARD) -> PointerButton.Forward
            else -> error("the platform names no pointer button for $button")
        }

private const val X11_BACK = 5
private const val X11_FORWARD = 6

private fun platformKey(key: Key): PlatformKey =
    PlatformKey.entries.firstOrNull { composeKey(it) == key } ?: error("the platform names no key for $key")
