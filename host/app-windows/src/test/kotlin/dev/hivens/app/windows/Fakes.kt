package dev.hivens.app.windows

import dev.hivens.draw.api.DrawTarget
import dev.hivens.draw.api.DrawTargets
import dev.hivens.draw.api.DrawsWith
import dev.hivens.platform.api.CaretArea
import dev.hivens.platform.api.Display
import dev.hivens.platform.api.Platform
import dev.hivens.platform.api.PlatformEvent
import dev.hivens.platform.api.PlatformListener
import dev.hivens.platform.api.PlatformSubscription
import dev.hivens.platform.api.FrameListener
import dev.hivens.platform.api.WindowHandle
import dev.hivens.platform.api.WindowVisibility
import dev.hivens.textinput.api.TextInput
import dev.hivens.toolkit.api.Toolkit
import dev.hivens.toolkit.api.ToolkitRoot
import dev.hivens.window.api.FramePart
import dev.hivens.window.api.PressTest
import dev.hivens.window.api.Window
import dev.hivens.window.api.WindowAllows
import dev.hivens.window.api.WindowIcon
import dev.hivens.window.api.WindowSpec
import dev.hivens.window.api.WindowState
import dev.hivens.window.api.Windows
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.jetbrains.skia.Canvas
import kotlin.coroutines.CoroutineContext

/**
 * The host contracts answered by hand, so what this module actually does can be checked without a compositor, a GPU
 * or a Compose runtime.
 *
 * None of this stands in for a provider: a provider is honestly checked only against the real windowing system, and
 * the live probes beside each one do that. What is checked here is the logic that sits above every provider, which is
 * where the bugs of this module would be: an event handed to the wrong window, a crash taking the process with it, a
 * caret told to the system twice.
 */
class Say {
    private val lines = ArrayList<String>()
    fun it(line: String) { lines += line }
    fun said(): List<String> = lines.toList()
    fun saidAbout(what: String): List<String> = lines.filter { what in it }
    /** How many times exactly that line was said, where a substring would also match a longer one. */
    fun howOften(line: String): Int = lines.count { it == line }
    fun clear() = lines.clear()
}

/** What a test asks the fake pump to do next, in order. */
sealed interface Step {
    /** The pump reports an event. */
    data class Report(val event: PlatformEvent) : Step

    /** The loop decides to draw. */
    data object Frame : Step

    /** Something that is not the windowing system happens between two passes, a coroutine finishing say. */
    data class Then(val body: () -> Unit) : Step
}

/**
 * A pump a test turns by hand.
 *
 * It owns the thread the way the real one does, drains what was dispatched to it before each step, and runs out of
 * steps rather than blocking. Running out without anybody having stopped it is a failure and said so: that is a test
 * whose application never ended, which on a real pump would hang.
 */
class FakePlatform(private val say: Say = Say()) : Platform {

    private val steps = ArrayDeque<Step>()
    private val queued = ArrayDeque<Runnable>()
    private val listeners = ArrayList<PlatformListener>()
    private val frames = ArrayList<FrameListener>()

    private var onThread = false
    private var stopped = false
    var invalidated = 0
        private set
    var nanos = 0L
        private set

    /** What a test wants to happen, in order. Added before [run] or from inside a step. */
    fun will(vararg step: Step) { steps += step }

    override val main: CoroutineDispatcher = object : CoroutineDispatcher() {
        override fun dispatch(context: CoroutineContext, block: Runnable) { queued += block }
    }

    override fun onMain(): Boolean = onThread

    override fun displays(): List<Display> = emptyList()

    override fun listen(listener: PlatformListener): PlatformSubscription {
        listeners += listener
        return PlatformSubscription { listeners -= listener }
    }

    override fun onFrame(listener: FrameListener): PlatformSubscription {
        frames += listener
        return PlatformSubscription { frames -= listener }
    }

    override fun invalidate() { invalidated++ }

    override fun run() {
        onThread = true
        try {
            while (!stopped) {
                drain()
                if (stopped) break
                val step = steps.removeFirstOrNull()
                    ?: error("the pump ran out of steps and nothing stopped it: the application never ended")
                when (step) {
                    is Step.Report -> listeners.toList().forEach { it.onEvent(step.event) }
                    is Step.Frame -> {
                        nanos += 16_666_667L
                        frames.toList().forEach { it.onFrame(nanos) }
                    }
                    is Step.Then -> step.body()
                }
            }
            drain()
        } finally {
            onThread = false
        }
        say.it("pump stopped")
    }

    override fun stop() { stopped = true }

    private fun drain() {
        while (queued.isNotEmpty()) queued.removeFirst().run()
    }
}

/** Windows that exist only as the numbers the platform would call them by. */
class FakeWindows(private val say: Say) : Windows {

    private val opened = MutableStateFlow<List<Window>>(emptyList())
    override val all: StateFlow<List<Window>> = opened.asStateFlow()

    /** What the windowing system hands back instead of what was asked for, as every tiling one does. */
    var gives: ((WindowSpec) -> WindowState)? = null

    /** What the windowing system throws instead of opening, or null to open. */
    var refuses: (WindowSpec) -> Throwable? = { null }

    /** What every window was asked for, the refused ones too. */
    val asked = ArrayList<WindowSpec>()

    private var next = 1L

    override fun open(spec: WindowSpec): Window {
        asked += spec
        refuses(spec)?.let { throw it }
        val handle = WindowHandle(next++)
        val gave = gives?.invoke(spec) ?: WindowState(
            width = spec.width,
            height = spec.height,
            x = spec.x ?: 0,
            y = spec.y ?: 0,
            visibility = spec.visibility,
            allows = spec.allows,
        )
        val window = FakeWindow(handle, gave, say) { opened.value = opened.value - it }
        opened.value = opened.value + window
        say.it("window ${handle.id} open")
        return window
    }
}

class FakeWindow(
    override val handle: WindowHandle,
    gave: WindowState,
    private val say: Say,
    private val forget: (Window) -> Unit,
) : Window {

    private val _state = MutableStateFlow(gave)
    override val state: StateFlow<WindowState> = _state.asStateFlow()

    var icon: WindowIcon? = null
        private set
    var title: String = ""
        private set
    var press: PressTest? = null
        private set
    var minimum: Pair<Int, Int>? = null
        private set
    var closed = false
        private set

    /** What the test says the windowing system did, which is the only thing that ever changes a window's state. */
    fun became(change: WindowState.() -> WindowState) { _state.value = _state.value.change() }

    override fun resize(width: Int, height: Int) { say.it("window ${handle.id} resize ${width}x$height") }
    override fun move(x: Int, y: Int) { say.it("window ${handle.id} move $x,$y") }
    override fun icon(icon: WindowIcon?) { this.icon = icon }
    override fun allow(allows: WindowAllows) { _state.value = _state.value.copy(allows = allows) }
    override fun minimumSize(width: Int, height: Int) { minimum = width to height }
    override fun show(visibility: WindowVisibility) { _state.value = _state.value.copy(visibility = visibility) }
    override fun visible(visible: Boolean) { _state.value = _state.value.copy(visible = visible) }
    override fun raise() { say.it("window ${handle.id} raise") }
    override fun title(title: String) { this.title = title }
    override fun frame(part: FramePart) { say.it("window ${handle.id} frame ${part.id}") }
    override fun takesPress(test: PressTest?) { press = test }
    override fun requestClose() { say.it("window ${handle.id} asked to close") }

    override fun close() {
        closed = true
        forget(this)
        say.it("window ${handle.id} closed")
    }
}

/** Somewhere to draw that draws nowhere. */
class FakeTargets(private val say: Say, override val drawsWith: DrawsWith = DrawsWith.Processor) : DrawTargets {
    val made = ArrayList<FakeTarget>()

    /** Thrown instead of making a target, as a system that gives the window no context does. */
    var refuses: (() -> Throwable)? = null

    override fun open(handle: Long, width: Int, height: Int): DrawTarget {
        refuses?.let { throw it() }
        return FakeTarget(handle, width, height, say).also { made += it }
    }
}

class FakeTarget(val handle: Long, width: Int, height: Int, private val say: Say) : DrawTarget {
    override var width = width
        private set
    override var height = height
        private set
    var frames = 0
        private set
    var closed = false
        private set

    // A canvas is Skia's and a test has no surface to make one from, so nothing here hands one out. Whether a frame
    // reaches the canvas is the drawing provider's own probe to answer, against a real context.
    override fun frame(block: (Canvas) -> Unit) { frames++ }

    override fun resize(width: Int, height: Int) {
        this.width = width
        this.height = height
    }

    override fun close() {
        closed = true
        say.it("target $handle closed")
    }
}

/** An interface made of nothing: it remembers what it was given and throws when a test tells it to. */
class FakeToolkit(private val say: Say) : Toolkit<String> {

    val roots = ArrayList<FakeRoot>()

    /** Thrown instead of opening, for the case where making an interface is itself what fails. */
    var refuses: (() -> Throwable)? = null

    override fun open(window: Window, target: DrawTarget, content: String): ToolkitRoot {
        refuses?.let { throw it() }
        say.it("interface '$content' in window ${window.handle.id}")
        return FakeRoot(content, window.handle, say).also { roots += it }
    }
}

class FakeRoot(val content: String, private val handle: WindowHandle, private val say: Say) : ToolkitRoot {

    private val _caret = MutableStateFlow<CaretArea?>(null)
    override val caret: StateFlow<CaretArea?> = _caret.asStateFlow()

    val took = ArrayList<PlatformEvent>()
    var frames = 0
        private set
    var closed = false
        private set

    /** What the interface throws, and on which call. */
    var crashOnEvent: (() -> Throwable)? = null
    var crashOnDraw: (() -> Throwable)? = null

    fun wantsTypingAt(caret: CaretArea?) { _caret.value = caret }

    override fun deliver(event: PlatformEvent) {
        crashOnEvent?.let { throw it() }
        took += event
    }

    override fun draw(nanos: Long) {
        crashOnDraw?.let { throw it() }
        frames++
    }

    override fun close() {
        closed = true
        say.it("interface '$content' of window ${handle.id} closed")
    }
}

/** What the system was told about typing, and nothing else. */
class FakeTyping : TextInput {
    val told = ArrayList<String>()
    override fun start(window: WindowHandle, caret: CaretArea) {
        told += "start ${window.id} at ${caret.x},${caret.y}"
    }
    override fun stop(window: WindowHandle) {
        told += "stop ${window.id}"
    }
}
