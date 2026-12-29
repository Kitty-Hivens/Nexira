@file:OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)

package dev.hivens.toolkit.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerButton as ComposeButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.platform.FrameRecomposer
import androidx.compose.ui.platform.PlatformContext
import androidx.compose.ui.platform.PlatformRootForTest
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.platform.registerSkikoComposeImplementation
import androidx.compose.ui.scene.CanvasLayersComposeScene
import androidx.compose.ui.semantics.SemanticsOwner
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import dev.hivens.cursor.api.Cursors
import dev.hivens.cursor.compose.NoPointer
import dev.hivens.draw.api.DrawTarget
import dev.hivens.platform.api.CaretArea
import dev.hivens.platform.api.Platform
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.ClipboardOwner
import java.awt.datatransfer.UnsupportedFlavorException
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.NativeClipboard
import dev.hivens.clipboard.api.Clipboard as SystemClipboard
import dev.hivens.platform.api.PlatformEvent
import dev.hivens.platform.api.PointerButton
import dev.hivens.toolkit.api.Toolkit
import dev.hivens.toolkit.api.ToolkitRoot
import dev.hivens.window.api.Window
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.slf4j.LoggerFactory
import androidx.compose.runtime.snapshots.ObserverHandle
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.EmptyCoroutineContext

/**
 * Compose answering the toolkit contract, and THE ONE FILE in this launcher that reaches into Compose's internals.
 *
 * `registerSkikoComposeImplementation`, `CanvasLayersComposeScene`, `FrameRecomposer`, `PlatformContext.Empty` and the
 * AWT-typed path for typed characters are all here and nowhere else, on purpose. None of them is a public contract, so
 * a Compose bump can move any of them. Kept in one small file, such a bump breaks this file with a clear error and the
 * test beside it that renders a frame; spread about, it would break the host in pieces and the project would end up
 * afraid to raise Compose. Anything added here that is public Compose belongs in another file.
 *
 * What the scene is: Compose's own name for what the launcher's own scheme calls a composition, one tree in one window
 * that takes the input and is swapped whole.
 */
class ComposeToolkit @JvmOverloads constructor(
    private val platform: Platform,
    /**
     * What the pointer's shape is asked of, where the assembly brought something that draws one.
     *
     * Taken here rather than published the way the caret is, and the difference is worth saying out loud because the
     * caret right below looks like the pattern to copy. The caret is published because it belongs to a WINDOW: text
     * entry is switched on per window, so only whoever holds every window can decide which one the system is told
     * about. A cursor names no window, the contract says so in as many words, and it is set from the one thread
     * Compose already asks on. So there is nothing for anybody in the middle to decide, and a contract member added
     * to carry it would be a hop for its own sake.
     *
     * Optional, like every other way of reaching the system here: an interface nobody points at wants no cursor, and
     * an assembly that leaves it out draws the one the desktop already had.
     *
     * Overloads are generated so that something compiled against the one-argument form goes on calling it. Kotlin
     * otherwise folds a default into one constructor taking every parameter, which is a binary break dressed as an
     * addition, and this project has already paid for that lesson once.
     */
    private val cursors: Cursors? = null,
    /**
     * Where a copy goes and a paste comes from, where the assembly brought something that holds one.
     *
     * Optional for the same reason the cursor above is: an assembly that names no provider has no clipboard, a field
     * copies nowhere and pastes nothing, and nothing fails. What it must not be is the toolkit reaching for a system
     * clipboard of its own, which is what the launcher did through AWT: with no AWT window to own one, that failed
     * silently, and copying did not work anywhere in the interface.
     */
    private val clipboard: SystemClipboard? = null,
) : Toolkit<ComposeUi> {

    private val log = LoggerFactory.getLogger(ComposeToolkit::class.java)

    override fun open(window: Window, target: DrawTarget, content: ComposeUi): ToolkitRoot {
        check(platform.onMain()) { "an interface is opened on the platform's thread, see Platform.main" }
        registerSkiko()
        log.info("Compose interface on window {}, {}x{}", window.handle.id, target.width, target.height)
        return ComposeRoot(platform, window, target, cursors, clipboard, content.body)
    }

    private companion object {
        // Process-wide and done once, on the platform's thread, so no lock is needed to guard it.
        private var registered = false

        fun registerSkiko() {
            if (registered) return
            registerSkikoComposeImplementation()
            registered = true
        }
    }
}

/**
 * An interface written in Compose, which is what [ComposeToolkit] is given to draw.
 *
 * A wrapper round the composable rather than the composable itself, so the toolkit contract's type parameter stays an
 * ordinary type and nothing about Compose's function types has to hold for the contract to compile.
 */
class ComposeUi(val body: @Composable () -> Unit)

/** One Compose tree in one window: the scene, the recomposer, the input bridge and the frame. */
internal class ComposeRoot(
    private val platform: Platform,
    window: Window,
    private val target: DrawTarget,
    private val cursors: Cursors?,
    clipboard: SystemClipboard?,
    body: @Composable () -> Unit,
) : ToolkitRoot {

    private val log = LoggerFactory.getLogger(ComposeRoot::class.java)

    private val _caret = MutableStateFlow<CaretArea?>(null)
    override val caret: StateFlow<CaretArea?> = _caret.asStateFlow()

    /**
     * What the window is, as SNAPSHOT state rather than as a flow read through a getter.
     *
     * This is not a style choice and getting it wrong is silent. Compose reacts to what it read inside a snapshot, so
     * a plain getter over a `StateFlow` is read once and never again: a window that was not focused yet when the tree
     * was built stays unfocused as far as Compose is concerned forever, the focus system takes back the focus a field
     * just got, and a field that looks focused never asks for an input method. Measured behaving exactly that way
     * before these were state.
     *
     * Declared BEFORE the scene, because the scene reads the container's size while it is being constructed.
     */
    private var focused by mutableStateOf(window.state.value.focused)
    private var container by mutableStateOf(IntSize(target.width, target.height))

    /** What the tree puts off, on the platform's thread and for as long as the tree is there. */
    private val later = CoroutineScope(platform.main + SupervisorJob())

    /** What ended the interface outside of a frame, until a frame is there to say it. */
    @Volatile
    private var fallen: Throwable? = null

    /**
     * A recomposition runs in a coroutine, and so does every effect in it. What one throws ends the recomposer and
     * reaches nobody who knows the window: the interface stood there as a picture of itself that answered nothing.
     * Kept here, it is thrown out of the next frame, where whoever runs the window looks for it.
     */
    private val falls = CoroutineExceptionHandler { _, thrown ->
        if (fallen == null) fallen = thrown else log.error("The interface had fallen over already", thrown)
        platform.invalidate()
    }

    /** What takes a press where, which [takesPress] answers from. Filled by [RootContext] before the scene exists. */
    private val pressables = Pressables()

    /** The one clipboard of the interface, see [RootContext.clipboard]. Declared before the context that answers it. */
    private val composeClipboard: Clipboard = clipboard?.let { ComposeClipboard(it, platform) } ?: NoClipboard

    private val context = RootContext()

    /**
     * The recomposer asks the platform for a frame instead of running a loop of its own. That is what keeps an idle
     * launcher at no cost: nothing asks, nothing is drawn, and the pump sleeps.
     *
     * It is given the platform's own dispatcher, and that is load-bearing rather than tidy. [FrameRecomposer] says in
     * as many words that what it is handed must be confined to a single thread, and it layers its two queues over it,
     * one for coroutine dispatch and one for composition effects. What it was handed before was `Dispatchers.Unconfined`,
     * which is the opposite of confined: a continuation on it resumes on whichever thread finished the thing it was
     * waiting for, and the queue above it asks the same dispatcher whether a hop is needed and is told no. So an effect
     * waiting on a picture ran its composition work on the loader's thread, beside a frame being measured and drawn on
     * this one, and the tree was mutated in the middle of a pass over it. The crashes reading
     * `LayoutNode N not found in RectList` and `LayoutNode should be attached to an owner` are that.
     */
    private val recomposer = FrameRecomposer(platform.main + falls) { platform.invalidate() }

    private val scene = CanvasLayersComposeScene(
        frameRecomposer = recomposer,
        density = Density(window.state.value.scale.takeIf { it > 0f } ?: 1f),
        size = IntSize(target.width, target.height),
        platformContext = context,
        // Both of these default to doing nothing, and leaving them so is a frame that is never asked for. The
        // recomposer above asks for one when a RECOMPOSITION is due, which is the only path that was wired, so a
        // change that needs no recomposition was simply not drawn: something written into state that only a
        // measure or a draw lambda reads, which is most of what moves in this launcher. It stayed invisible while
        // anything on screen was animating, because an animation asks for every frame anyway.
        invalidateLayout = ::frameWanted,
        invalidateDraw = ::frameWanted,
    )

    /** Which buttons are down, so a move carries them: Compose is told the state, not the change. */
    private val down = HashSet<PointerButton>()

    /** Where the pointer last was, for the events that report no position of their own. */
    private var at = Offset.Zero

    /** Whether an input method is mid-word, which decides where the next committed text goes. See [commit]. */
    private var composing = false

    private var closed = false

    /** Whether a frame is being made right now, see [frameWanted]. */
    @Volatile
    private var drawing = false

    /** Whether the pointer is hidden right now, because the interface asked for [NoPointer] over what it is on. */
    private var hidden = false

    /** The time pointer events are stamped with, set by a test that times a gesture. Null is Compose's own clock. */
    internal var eventTime: Long? = null

    /** Set from the first write nobody has been told of until they are, so a hundred writes are one word. */
    private val untold = AtomicBoolean(false)

    /** See [tellOfWrites]. Let go of with the interface. */
    private val writes: ObserverHandle = Snapshot.registerGlobalWriteObserver { tellOfWrites() }

    init {
        scene.setContent(content = body)
    }

    /**
     * The scene has something new to show.
     *
     * Said in the middle of a frame it is mostly about that same frame: an animation steps its value, the scene hears
     * of it and asks, and the picture is painted a moment later with the new value in it. Passed on regardless, that
     * ask drew the window a second time with nothing changed, for every step of everything that moves. So a frame
     * under way keeps it, and asks once at its end whether anything is left.
     */
    private fun frameWanted() {
        if (!drawing) platform.invalidate()
    }

    /**
     * State was written outside of a frame: an answer arrived from the network, a flow took a value.
     *
     * Compose looks at such writes only once it is told there are some. On a desktop its own `GlobalSnapshotManager`
     * tells it, over the AWT event thread, and with no AWT here nobody did: what came from another thread stood unseen
     * until the pointer moved or something else asked for a frame. Telling costs a frame only where what was written
     * is on screen, so a launcher nobody looks for anything in still draws nothing.
     */
    private fun tellOfWrites() {
        // A frame publishes what is written in it by itself, on both sides of the recomposition.
        if (drawing || !untold.compareAndSet(false, true)) return
        platform.main.dispatch(EmptyCoroutineContext) {
            untold.set(false)
            if (!closed) Snapshot.sendApplyNotifications()
        }
    }

    override fun deliver(event: PlatformEvent) {
        if (closed) return
        when (event) {
            is PlatformEvent.Resized -> {
                target.resize(event.width, event.height)
                scene.size = IntSize(event.width, event.height)
                container = IntSize(event.width, event.height)
            }
            is PlatformEvent.ScaleChanged -> if (event.scale > 0f) scene.density = Density(event.scale)
            is PlatformEvent.PointerMoved -> {
                at = Offset(event.x, event.y)
                pointer(PointerEventType.Move)
            }
            is PlatformEvent.PointerButtonChanged -> {
                at = Offset(event.x, event.y)
                if (event.down) down += event.button else down -= event.button
                pointer(
                    if (event.down) PointerEventType.Press else PointerEventType.Release,
                    button = composeButton(event.button),
                )
            }
            is PlatformEvent.Scrolled -> {
                at = Offset(event.x, event.y)
                pointer(PointerEventType.Scroll, scrollDelta = Offset(event.dx, event.dy))
            }
            // Only leaving is reported. Coming in is the next move, which carries a position, and a crossing does not.
            is PlatformEvent.PointerCrossed -> if (!event.inside) pointer(PointerEventType.Exit)
            is PlatformEvent.KeyChanged -> scene.sendKeyEvent(
                KeyEvent(
                    key = composeKey(event.key),
                    type = if (event.down) KeyEventType.KeyDown else KeyEventType.KeyUp,
                    isCtrlPressed = event.modifiers.control,
                    isShiftPressed = event.modifiers.shift,
                    isAltPressed = event.modifiers.alt,
                    isMetaPressed = event.modifiers.meta,
                ),
            )
            is PlatformEvent.TextCommitted -> commit(event.text)
            is PlatformEvent.TextComposing -> compose(event.text)
            is PlatformEvent.FocusChanged -> {
                focused = event.focused
                // The write happens off a frame, so nothing would publish it and nothing would ask to draw. A
                // snapshot write on its own is not a request for a frame, and treating it as one is what would make
                // an idle launcher spin.
                platform.invalidate()
            }
            else -> {}
        }
    }

    override fun takesPress(x: Float, y: Float): Boolean = !closed && pressables.at(x, y)

    /** A key event straight into the scene, and whether anything took it, for a test that models a host's fallback. */
    fun sendKeyEvent(event: KeyEvent): Boolean = scene.sendKeyEvent(event)

    /** The semantics of every tree the scene shows, for a test that reads what is on screen. */
    val semanticsOwners: Collection<SemanticsOwner> get() = pressables.trees

    override fun draw(nanos: Long) {
        if (closed) return
        fallen?.let { throw it }
        // Changes made off the frame, by a coroutine or by an event just delivered, are published before the frame
        // reads them. Without this a press is seen a frame late, which feels like the interface lagging the pointer.
        drawing = true
        try {
            Snapshot.sendApplyNotifications()
            recomposer.performFrame(nanos)
            // And what the frame's own callbacks wrote: an animation steps its value in there.
            Snapshot.sendApplyNotifications()
            scene.measureAndLayout()
            target.frame { canvas -> scene.draw(canvas.asComposeCanvas()) }
        } finally {
            drawing = false
        }
        if (scene.hasPendingMeasureOrLayout || scene.hasPendingDraw) platform.invalidate()
        publishCaret()
    }

    override fun close() {
        if (closed) return
        closed = true
        writes.dispose()
        // A pointer hidden for a drag belongs to the tree that asked for it, and the tree is going. Without this, an
        // interface that fell over mid drag would leave the person with no pointer on the desktop and no way back.
        if (hidden) {
            val _ = runCatching { cursors?.visible(true) }
            hidden = false
        }
        scene.close()
        // The recomposer is its own thing to let go of, and letting it go is what cancels the coroutine running the
        // recomposition loop. The interface is replaced wholesale on every crash and once at every start, so a
        // recomposer left behind is one per restart, each still holding the callback that asks for a frame.
        recomposer.close()
        later.cancel()
        _caret.value = null
    }

    /** Runs [block] on the platform's thread once [delayMillis] are over, unless what comes back is called first. */
    private fun putOff(delayMillis: Long, block: Runnable): Runnable {
        val waiting = later.launch {
            delay(delayMillis)
            block.run()
        }
        return Runnable { waiting.cancel() }
    }

    /** A finger on the scene, which no event of the platform tells of. For a test of what a phone does. */
    fun touch(type: PointerEventType, at: Offset) {
        scene.sendPointerEvent(type, at, type = PointerType.Touch)
    }

    private fun pointer(type: PointerEventType, scrollDelta: Offset = Offset.Zero, button: ComposeButton? = null) {
        val time = eventTime
        if (time == null) {
            scene.sendPointerEvent(type, at, scrollDelta = scrollDelta, buttons = buttons(), button = button)
        } else {
            scene.sendPointerEvent(
                type, at, scrollDelta = scrollDelta, timeMillis = time, buttons = buttons(), button = button,
            )
        }
    }

    private fun buttons(): PointerButtons = PointerButtons(
        isPrimaryPressed = PointerButton.Primary in down,
        isSecondaryPressed = PointerButton.Secondary in down,
        isTertiaryPressed = PointerButton.Middle in down,
        isBackPressed = PointerButton.Back in down,
        isForwardPressed = PointerButton.Forward in down,
    )

    /**
     * Text that is finished.
     *
     * What an input method composed is committed through the input method, so the field replaces what it was showing
     * underlined. Plain typing goes in as typed key events instead, the way a Compose desktop window delivers it, so
     * it lands at the caret wherever the caret is rather than only in a field that asked for an input method.
     */
    private fun commit(text: String) {
        composing = false
        val session = context.request
        if (session != null) {
            session.editText { commitText(text, 1) }
            return
        }
        text.forEach { scene.sendKeyEvent(typed(it)) }
    }

    /**
     * A word an input method is still holding open, shown underlined until it is committed.
     *
     * Through the session's own editor, like [commit], and for the same reason: the edit commands this used to go
     * through are the LEGACY text input path, which only the old text field listens to. Every field the launcher
     * draws is the new one, so composing a word did nothing at all here, silently, and nobody noticed because an
     * input method is not what a Latin or Cyrillic keyboard goes through.
     */
    private fun compose(text: String) {
        composing = text.isNotEmpty()
        context.request?.editText { setComposingText(text, 1) }
    }

    private fun publishCaret() {
        val rect = context.request?.focusedRectInRoot?.invoke()
        _caret.value = rect?.let {
            CaretArea(it.left.toInt(), it.top.toInt(), it.width.toInt().coerceAtLeast(1), it.height.toInt().coerceAtLeast(1))
        }
    }

    /**
     * What Compose asks of the thing a scene runs in, which here is almost nothing: the window's focus, and somewhere
     * for a text field to ask for an input method.
     *
     * Starting the input method ITSELF is not done here. That is the windowing system's call, so this records the
     * request and publishes where the caret is, and whoever owns the system reads [caret] and acts.
     */
    private inner class RootContext : PlatformContext.Empty() {

        var request: PlatformTextInputMethodRequest? = null

        override val windowInfo: WindowInfo = object : WindowInfo {
            override val isWindowFocused: Boolean get() = focused
            override val containerSize: IntSize get() = container
        }

        /**
         * The clipboard every tree of the scene is given, its own and each popup's or dialog's over it.
         *
         * Answered here rather than provided at the root of the content, because each of those trees provides its
         * owner's clipboard again, and the owner asks this. Provided at the root, a field in a Compose popup or dialog
         * got the default instead, which reaches for AWT's system clipboard and finds none.
         */
        override val clipboard: Clipboard get() = composeClipboard

        /**
         * Told of every tree of nodes the scene makes, its own and one for each layer over it, before anything is in it.
         *
         * Named for tests and used here because it is the one place Compose hands each of them over. See [PutOffWork].
         */
        override val rootForTestListener = object : PlatformContext.RootForTestListener {
            override fun onRootForTestCreated(root: PlatformRootForTest) {
                PutOffWork.runIn(root.semanticsOwner, ::putOff)
            }

            override fun onRootForTestDisposed(root: PlatformRootForTest) = Unit
        }

        /**
         * Told as each tree's semantics comes, changes and goes, the scene's own and one per layer over it. What is
         * pressable where is read from them, see [Pressables].
         */
        override val semanticsOwnerListener = object : PlatformContext.SemanticsOwnerListener {
            override fun onSemanticsOwnerAppended(semanticsOwner: SemanticsOwner) = pressables.appended(semanticsOwner)

            override fun onSemanticsOwnerRemoved(semanticsOwner: SemanticsOwner) = pressables.removed(semanticsOwner)

            override fun onSemanticsChange(semanticsOwner: SemanticsOwner) = pressables.changed()

            override fun onLayoutChange(semanticsOwner: SemanticsOwner, semanticsNodeId: Int) = pressables.changed()
        }

        /**
         * The pointer's shape, which Compose asks for as it crosses what is drawn.
         *
         * This default does NOTHING in Compose, which is the whole reason it is written out here: every
         * `pointerHoverIcon` in the launcher, and the look's entire cursor axis, went into that empty body, so no
         * hand appeared over a button and no bar over a text field.
         *
         * Asked while a press is being handled or a layout measured, which is the platform's own thread, so the
         * contract's rule about which thread is already kept. Held to rather than asserted all the same: a pointer's
         * shape is not worth taking an interface down for.
         */
        override fun setPointerIcon(pointerIcon: PointerIcon) {
            val system = cursors ?: return
            runCatching {
                // A pointer that asks for none at all is the other question the contract answers, so it is answered
                // there rather than drawn as a shape. What is held is whether it is hidden NOW: the ask arrives per
                // frame while a drag is on, and telling the windowing system to hide an already hidden pointer every
                // frame is a call per frame for nothing.
                val hide = pointerIcon == NoPointer
                if (hide != hidden) {
                    system.visible(!hide)
                    hidden = hide
                }
                if (!hide) system.show(cursorShape(pointerIcon))
            }.onFailure { log.warn("The pointer could not be given the shape the interface asked for", it) }
        }

        override suspend fun startInputMethod(request: PlatformTextInputMethodRequest): Nothing {
            this.request = request
            publishCaret()
            try {
                awaitCancellation()
            } finally {
                this.request = null
                _caret.value = null
            }
        }
    }
}

/**
 * The source of the AWT key events Compose's text field reads typed characters from. No window is ever made of it, and
 * it is made only once somebody types, so a launcher nobody typed in never touches AWT.
 *
 * This is the one AWT type left in the host, and it is here rather than hidden because it is a thing to be rid of: the
 * typed-character path on Compose desktop carries `java.awt.event.KeyEvent` as the native event, and until that
 * changes upstream a key typed on SDL has to arrive dressed as one.
 */
private val eventSource: java.awt.Component by lazy { java.awt.Canvas() }

/**
 * One typed character for a field that has no input session yet.
 *
 * Dressed as an AWT key event because the desktop half of Compose decides whether a character was TYPED by looking at
 * that native event and at nothing else (`isTypedEvent` in foundation), and a field takes a typed character through
 * the key path whether or not it ever asked for an input session. Making the event needs a `Component` as its source,
 * and constructing one of those loads libawt, libawt_xawt and libX11, measured. It is `by lazy`, so a launcher where
 * every field is given its session before anybody types never builds one.
 */
private fun typed(ch: Char): KeyEvent {
    val awt = java.awt.event.KeyEvent(
        eventSource,
        java.awt.event.KeyEvent.KEY_TYPED,
        System.currentTimeMillis(),
        0,
        java.awt.event.KeyEvent.VK_UNDEFINED,
        ch,
    )
    return KeyEvent(key = Key.Unknown, type = KeyEventType.Unknown, codePoint = ch.code, nativeEvent = awt)
}

/**
 * The clipboard the assembly brought, as the one Compose asks for.
 *
 * Compose carries what is copied as a [ClipEntry], which on this platform wraps a `Transferable`, so text goes in and
 * out through one. That is a data holder and not the AWT toolkit: it starts no event thread and needs no window, which
 * is the whole difference from the system clipboard reached through `Toolkit.getDefaultToolkit()`.
 *
 * Only text crosses. Anything else a `ClipEntry` could carry is left alone rather than flattened into a string.
 */
private class ComposeClipboard(
    private val held: SystemClipboard,
    private val platform: Platform,
) : Clipboard {

    override suspend fun getClipEntry(): ClipEntry? =
        onPlatform { held.text() }?.let { ClipEntry(StringSelection(it)) }

    override suspend fun setClipEntry(clipEntry: ClipEntry?) {
        val text = (clipEntry?.nativeClipEntry as? Transferable)?.text() ?: return
        onPlatform { held.put(text) }
    }

    /**
     * What a text field's context menu asks, synchronously, to decide whether Paste is offered.
     *
     * Compose's own default for this throws, so without an answer a right press on any field took the interface down.
     * The menu takes only `java.awt.datatransfer.Clipboard` for an answer, so [held] is handed over in that shape. The
     * class is from the `java.datatransfer` module, which starts no toolkit and loads no native library.
     */
    @Suppress("OVERRIDE_DEPRECATION")
    override val nativeClipboard: NativeClipboard = HeldClipboard(held, platform)

    /**
     * On the thread the windowing system insists on, which the clipboard contract says every one of its calls belongs
     * on. Compose asks from wherever it handles the key, and these are suspend functions, so the hop is a context
     * change rather than a blocked thread. Skipped where the caller is already there, which is what the platform
     * offers [Platform.onMain] for.
     */
    private suspend fun <T> onPlatform(body: () -> T): T =
        if (platform.onMain()) body() else withContext(platform.main) { body() }
}

/**
 * [held] in the shape Compose's text menu asks synchronously.
 *
 * Read only on the platform's thread, as the contract asks. Asked from anywhere else it logs that and answers that
 * there is nothing on it, and a write from elsewhere is sent there.
 */
internal class HeldClipboard(
    private val held: SystemClipboard,
    private val platform: Platform,
) : java.awt.datatransfer.Clipboard("nexira") {

    override fun getContents(requestor: Any?): Transferable? = text()?.let(::StringSelection)

    override fun getAvailableDataFlavors(): Array<DataFlavor> =
        if (isDataFlavorAvailable(DataFlavor.stringFlavor)) arrayOf(DataFlavor.stringFlavor) else emptyArray()

    override fun isDataFlavorAvailable(flavor: DataFlavor): Boolean =
        flavor == DataFlavor.stringFlavor && readable() && held.hasText()

    override fun getData(flavor: DataFlavor): Any =
        text()?.takeIf { flavor == DataFlavor.stringFlavor } ?: throw UnsupportedFlavorException(flavor)

    override fun setContents(contents: Transferable?, owner: ClipboardOwner?) {
        val text = contents?.text() ?: return
        if (platform.onMain()) held.put(text) else platform.main.dispatch(EmptyCoroutineContext) { held.put(text) }
    }

    private fun text(): String? = if (readable()) held.text() else null

    private fun readable(): Boolean = platform.onMain().also {
        if (!it) LoggerFactory.getLogger(HeldClipboard::class.java).warn("The clipboard was asked off the platform's thread, and nothing was read")
    }
}

/**
 * The clipboard of an assembly that brought none: a copy goes nowhere, a paste finds nothing, and nothing fails.
 * Compose's own default in its place reaches for AWT's system clipboard.
 */
private object NoClipboard : Clipboard {
    override suspend fun getClipEntry(): ClipEntry? = null

    override suspend fun setClipEntry(clipEntry: ClipEntry?) = Unit

    @Suppress("OVERRIDE_DEPRECATION")
    override val nativeClipboard: NativeClipboard = Unit
}

private fun Transferable.text(): String? =
    if (isDataFlavorSupported(DataFlavor.stringFlavor)) getTransferData(DataFlavor.stringFlavor) as? String else null
