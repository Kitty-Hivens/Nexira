package dev.hivens.app.windows

import dev.hivens.draw.api.DrawTarget
import dev.hivens.draw.api.DrawTargets
import dev.hivens.draw.api.DrawsWith
import dev.hivens.platform.api.CaretArea
import dev.hivens.platform.api.Platform
import dev.hivens.platform.api.PlatformEvent
import dev.hivens.platform.api.WindowVisibility
import dev.hivens.textinput.api.TextInput
import dev.hivens.toolkit.api.Toolkit
import dev.hivens.toolkit.api.ToolkitRoot
import dev.hivens.window.api.Window
import dev.hivens.window.api.WindowSpec
import dev.hivens.window.api.WindowSurface
import dev.hivens.window.api.Windows
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.slf4j.LoggerFactory
import kotlin.coroutines.EmptyCoroutineContext

/**
 * An application made of windows: each one running an interface, all of them driven by the one pump, until the last
 * closes or something asks to quit.
 *
 * The four contracts under this each answer one window's worth of question. A platform owns the thread and says what
 * happened; a window is opened and commanded; a target is drawn into; a toolkit runs an interface in one window. What
 * none of them answers is the shape an application actually has: several windows coming and going while one loop
 * turns, every event reaching the right one, an interface that died not leaving a window frozen on screen, and the
 * loop ending when there is nothing left to show. Each consumer wrote that by hand, which is what this exists
 * instead of.
 *
 * [C] is what the toolkit is given to draw, in that toolkit's own language, carried through from [Toolkit] unchanged.
 * That is what keeps the stack swappable: nothing here knows what an interface is written in.
 *
 * ```
 * val app = AppWindows(platform, windows, targets, ComposeToolkit(platform), typing)
 * val ended = app.run {
 *     open(WindowSpec(title = "Nexira"), ComposeUi { Shell() })
 * }
 * ```
 *
 * **Threads.** [run] owns the thread it is called on for as long as the application lives. Everything else belongs on
 * [Platform.main], which inside [run] is that same thread, with the exception of [quit], which may be called from
 * anywhere. The block [run] takes is called on it, which is why windows are opened from inside rather than before:
 * opening one is a call into the windowing system and so has to wait for the thread it insists on.
 */
class AppWindows<C : Any>(
    private val platform: Platform,
    private val windows: Windows,
    private var targets: DrawTargets,
    private val toolkit: Toolkit<C>,
    /**
     * Where the interface wants typing is told to the system through this, where an assembly brought one.
     *
     * Optional because an interface nobody types in wants no input method, and an assembly that leaves text input out
     * should not fail to open a window. Where it is absent, typing is simply never switched on, which on SDL means no
     * typed characters are reported at all: that is the provider's own rule and not this module hiding anything.
     */
    private val typing: TextInput? = null,
    /** What draws from here on where the system refused a window made for [targets]. */
    private val processor: () -> DrawTargets? = { DrawTargets.processor() },
) {

    private val log = LoggerFactory.getLogger(AppWindows::class.java)

    /** By the handle's id, in the order they opened, which is the order they are drawn in. */
    private val live = LinkedHashMap<Long, Live>()

    /** What the caret was last reported as per window, so the system is told only when it moved. */
    private val told = HashMap<Long, CaretArea>()

    private var running = false
    private var ever = false
    private var ended: Ended? = null
    private var quitting = false

    private val _drawsWith = MutableStateFlow(targets.drawsWith)

    /** What a window opened now is drawn with. It changes once at most, to the processor, see [open]. */
    val drawsWith: StateFlow<DrawsWith> = _drawsWith.asStateFlow()

    /** The windows of this application now, in the order they opened. */
    val all: List<AppWindow<C>> get() = live.values.toList()

    /**
     * Runs the application: calls [start] on the platform's thread to open the first window, then pumps and draws
     * until the last window closes or [quit] is called.
     *
     * Returns how it ended rather than only returning. The difference matters to whoever called: a quit is a person
     * leaving, and an application whose last window closed may have more to do, the launcher's own restart after a
     * crash being exactly that.
     *
     * [onQuitRequest] is what happens when the session, the dock or a shortcut the system owns asks the whole
     * application to close. The default quits. Something with unsaved work answers differently and asks first, which
     * is why it is a hook at all.
     *
     * A throw out of [start] means the application never started, and comes back out of here: there is no window to
     * report it in and nothing to recover to.
     */
    fun run(
        onQuitRequest: (AppWindows<C>) -> Unit = { it.quit() },
        start: AppWindows<C>.() -> Unit,
    ): Ended {
        // Once, like the pump under it, which says so in as many words. Starting over is not what this is for: the
        // launcher's own recovery after a crash reopens an interface INSIDE the loop, which is why [AppWindow.reopen]
        // exists, and a second loop over the same windowing system is a second owner of the one thread it allows.
        check(!ever) { "an application runs once, and this one already has" }
        ever = true
        running = true
        var failed: Throwable? = null
        val events = platform.listen { event ->
            if (event is PlatformEvent.QuitRequested) {
                runCatching { onQuitRequest(this) }
                    .onFailure { log.error("The application refused to answer a quit request", it) }
            } else {
                deliver(event)
            }
        }
        val frames = platform.onFrame { nanos -> frame(nanos) }
        // Queued rather than called: the loop below owns the thread from its first line, and this is what the thread
        // does first once it has it. Opening a window needs that thread, so there is nowhere earlier to do it.
        platform.main.dispatch(EmptyCoroutineContext) {
            runCatching { start() }.onFailure { crash ->
                failed = crash
                closeEverything()
                platform.stop()
            }
        }
        try {
            platform.run()
        } finally {
            events.cancel()
            frames.cancel()
            closeEverything()
            running = false
        }
        failed?.let { throw it }
        return ended ?: Ended.Quit
    }

    /**
     * Opens a window as [spec] asks and runs [content] in it.
     *
     * On the platform's thread. The target is made at the size the system GAVE rather than the size asked for: a
     * window manager that places windows itself hands back another, and a surface smaller than the window's
     * framebuffer draws into a corner of it, which reads as nothing having been drawn.
     *
     * [WindowSpec.surface] is filled in here, since it has to match what draws. A window refused for the GPU is opened
     * once more for the processor, which then draws every window opened after it. One already open keeps the target
     * it has.
     *
     * [onCloseRequest] is asked when the person closes this window. The default closes it. Anything that does
     * something else, a launcher hiding to its tray icon say, answers here, and a window nobody closes stays open.
     *
     * [onCrash] is called when the interface in this window threw. By then the interface is let go of and the window
     * is drawing nothing, but the WINDOW is still there, so the handler can put a fresh interface in it with
     * [AppWindow.reopen] and the person never sees it go. A handler that does not, and does not close the window
     * either, leaves a window that takes presses and answers none of them, so the window is closed for it.
     */
    fun open(
        spec: WindowSpec,
        content: C,
        onCloseRequest: (AppWindow<C>) -> Unit = { it.close() },
        onCrash: (AppWindow<C>, Throwable) -> Unit = { _, _ -> },
    ): AppWindow<C> {
        check(platform.onMain()) { "a window is opened on the platform's thread, see Platform.main" }
        val (window, target) = drawable(spec)
        val root = runCatching { toolkit.open(window, target, content) }.getOrElse { crash ->
            // Nothing was running yet, so there is nothing to report through onCrash and nobody to recover to: the
            // window and the target are given back, and the throw goes to whoever asked for the window.
            target.close()
            window.close()
            throw crash
        }
        val opened = Live(window, target, root, onCloseRequest, onCrash)
        live[window.handle.id] = opened
        window.takesPress { x, y -> opened.takesPress(x, y) }
        log.info("Window {} opened, {}x{}, drawn with {}", window.handle.id, target.width, target.height, targets.drawsWith)
        platform.invalidate()
        return opened
    }

    /** A window as [spec] asks with somewhere to draw in it. */
    private fun drawable(spec: WindowSpec): Pair<Window, DrawTarget> =
        try {
            windowFor(spec, targets)
        } catch (refused: Throwable) {
            drawableByProcessor(spec, refused)
        }

    /**
     * The one retry. Nothing changes where the processor is refused as well: then it was the window itself that the
     * system would not open.
     */
    private fun drawableByProcessor(spec: WindowSpec, refused: Throwable): Pair<Window, DrawTarget> {
        val instead = (if (targets.drawsWith == DrawsWith.Processor) null else processor()) ?: throw refused
        val made = try {
            windowFor(spec, instead)
        } catch (again: Throwable) {
            again.addSuppressed(refused)
            throw again
        }
        log.warn("The system refused a window drawn with {}, so this one and every later one are drawn with the processor", targets.drawsWith, refused)
        targets = instead
        _drawsWith.value = instead.drawsWith
        return made
    }

    private fun windowFor(spec: WindowSpec, drawing: DrawTargets): Pair<Window, DrawTarget> {
        val window = windows.open(spec.copy(surface = drawing.drawsWith.surface))
        val gave = window.state.value
        val target = try {
            drawing.open(
                window.handle.id,
                gave.width.takeIf { it > 0 } ?: spec.width,
                gave.height.takeIf { it > 0 } ?: spec.height,
            )
        } catch (refused: Throwable) {
            window.close()
            throw refused
        }
        return window to target
    }

    /**
     * Closes every window and ends the loop, which is what quitting an application is.
     *
     * Safe from any thread: the closing itself goes to the platform's thread, because it is a call into the windowing
     * system, and nothing else here is.
     */
    fun quit() {
        if (platform.onMain()) quitNow() else platform.main.dispatch(EmptyCoroutineContext) { quitNow() }
    }

    private fun quitNow() {
        if (quitting) return
        quitting = true
        if (ended == null) ended = Ended.Quit
        closeEverything()
        platform.stop()
    }

    private fun closeEverything() {
        live.values.toList().forEach { it.close() }
    }

    /** Hands [event] to the window it is about, or to every window where it is about the process. */
    private fun deliver(event: PlatformEvent) {
        val handle = event.window
        if (handle == null) {
            live.values.toList().forEach { it.deliver(event) }
            return
        }
        val at = live[handle.id] ?: return
        // Coming back onto the desktop asks for a frame.
        //
        // Not an optimisation but the thing that makes skipping frames safe at all. What is drawn asks for the next
        // frame from inside the one before it, so a frame that is never drawn is a chain that never starts again:
        // the window would come back showing whatever it last drew, frozen, with nothing left to wake it.
        if (event is PlatformEvent.VisibleChanged && event.visible) platform.invalidate()
        if (event is PlatformEvent.StateChanged && event.state != WindowVisibility.Minimized) platform.invalidate()
        // A close request is not handed to the interface: closing is the application's decision and not the tree's,
        // and a toolkit that was told would have to have a word for it.
        if (event is PlatformEvent.CloseRequested) at.asked() else at.deliver(event)
    }

    private fun frame(nanos: Long) {
        live.values.toList().forEach { it.drawFrame(nanos) }
        tellTheSystemWhereTypingIs()
    }

    /**
     * Whether there is any point drawing this window at all.
     *
     * A window put away to a tray icon or out of the way in the desktop's bar is not on screen, and what is drawn in
     * it goes nowhere. It carries on living, which is the point of putting one away rather than closing it, so the
     * interface is left alone and only the drawing is skipped: it comes back showing what it would have shown.
     */
    private fun Live.worthDrawing(): Boolean {
        val now = window.state.value
        return now.visible && now.visibility != WindowVisibility.Minimized && now.width > 0 && now.height > 0
    }

    /**
     * Tells the system where the caret is in the window that has the keyboard, and that there is none in the others.
     *
     * Only the focused window, because text entry is switched on per window and two windows both asking for an input
     * method is two sessions fighting over one keyboard. Only on a change, because the system is being told rather
     * than asked, and repeating it every frame would have an input method rebuilding its candidate list sixty times a
     * second.
     */
    private fun tellTheSystemWhereTypingIs() {
        val input = typing ?: return
        live.values.toList().forEach { at ->
            val want = if (at.window.state.value.focused) at.caret() else null
            val had = told[at.id]
            when {
                want == null -> if (had != null) {
                    told -= at.id
                    runCatching { input.stop(at.window.handle) }
                        .onFailure { log.warn("Could not switch typing off for window {}", at.id, it) }
                }
                want != had -> {
                    told[at.id] = want
                    runCatching { input.start(at.window.handle, want) }
                        .onFailure { log.warn("Could not tell the system where typing is in window {}", at.id, it) }
                }
            }
        }
    }

    /** One window with an interface running in it: the window, what it draws through, and the interface itself. */
    private inner class Live(
        override val window: Window,
        private val target: DrawTarget,
        private var root: ToolkitRoot,
        private val onCloseRequest: (AppWindow<C>) -> Unit,
        private val onCrash: (AppWindow<C>, Throwable) -> Unit,
    ) : AppWindow<C> {

        val id: Long get() = window.handle.id
        private var closed = false

        /** True between an interface dying and a fresh one being put in, when the window draws nothing. */
        private var dead = false

        fun caret(): CaretArea? = if (dead) null else root.caret.value

        fun takesPress(x: Float, y: Float): Boolean {
            if (closed || dead) return false
            return runCatching { root.takesPress(x, y) }
                .onFailure { log.warn("The interface of window {} could not say what is at a point", id, it) }
                .getOrDefault(false)
        }

        fun deliver(event: PlatformEvent) {
            if (closed || dead) return
            try {
                root.deliver(event)
            } catch (crash: Throwable) {
                died(crash)
            }
        }

        fun drawFrame(nanos: Long) {
            if (closed || dead || !worthDrawing()) return
            try {
                root.draw(nanos)
            } catch (crash: Throwable) {
                died(crash)
            }
        }

        fun asked() {
            if (closed) return
            try {
                onCloseRequest(this)
            } catch (crash: Throwable) {
                died(crash)
            }
        }

        override fun reopen(content: C) {
            check(platform.onMain()) { "an interface is replaced on the platform's thread, see Platform.main" }
            if (closed) return
            if (!dead) root.close()
            if (told.remove(id) != null) typing?.let { input -> val _ = runCatching { input.stop(window.handle) } }
            root = toolkit.open(window, target, content)
            dead = false
            platform.invalidate()
        }

        override fun close() {
            if (closed) return
            closed = true
            live.remove(id)
            if (told.remove(id) != null) {
                typing?.let { input -> val _ = runCatching { input.stop(window.handle) } }
            }
            if (!dead) runCatching { root.close() }.onFailure { log.warn("The interface of window {} would not close", id, it) }
            runCatching { target.close() }.onFailure { log.warn("The target of window {} would not close", id, it) }
            runCatching { window.close() }.onFailure { log.warn("Window {} would not close", id, it) }
            log.info("Window {} closed", id)
            if (live.isEmpty() && running) {
                if (ended == null) ended = Ended.LastWindowClosed
                platform.stop()
            }
        }

        /**
         * The interface in this window died.
         *
         * The interface is let go of at once, because a tree that threw is a tree nothing more should be asked of,
         * and the WINDOW is kept, because the handler may put a fresh interface in it and the person should not see
         * the window go and come back. A handler that does neither leaves a window drawing nothing, so it is closed.
         *
         * One interface crashing is not the other windows' fault, which is why this is per window rather than round
         * the loop: letting it out of the pump would take the whole process down.
         */
        private fun died(crash: Throwable) {
            log.error("The interface in window {} crashed", id, crash)
            dead = true
            runCatching { root.close() }.onFailure { log.warn("The dead interface of window {} would not close", id, it) }
            if (told.remove(id) != null) typing?.let { input -> val _ = runCatching { input.stop(window.handle) } }
            runCatching { onCrash(this, crash) }
                .onFailure { log.error("The crash in window {} could not be reported", id, it) }
            if (dead && !closed) {
                log.warn("Nothing put an interface back in window {}, so it closes", id)
                close()
            }
        }
    }
}

/** The surface a window has to be opened with to be drawn on this way. */
private val DrawsWith.surface: WindowSurface
    get() = when (this) {
        DrawsWith.Processor -> WindowSurface.None
        DrawsWith.OpenGL -> WindowSurface.OpenGL
        DrawsWith.Vulkan -> WindowSurface.Vulkan
        DrawsWith.Metal -> WindowSurface.Metal
    }

/**
 * One window of an application, with an interface running in it.
 *
 * What can be asked of the window itself is [Window]'s business and reached through it: the title, the icon, where it
 * sits, what the person may do to it, where its own frame is. What is here is only what having an interface inside
 * adds.
 */
interface AppWindow<C : Any> {

    /** The window, for everything a window answers. */
    val window: Window

    /**
     * Puts a fresh interface in this window, in place of the one there now.
     *
     * The window itself is not touched, which is the whole point: the launcher's recovery after a crash reloads the
     * interface, and a window taken down and opened again is a visible flash and a window manager putting it
     * somewhere else. On the platform's thread.
     */
    fun reopen(content: C)

    /**
     * Closes the window and lets go of the interface, the target and the window.
     *
     * Closing the last one ends the application's loop. On the platform's thread.
     */
    fun close()
}

/** How an application's loop ended. */
enum class Ended {
    /** Nothing is left to show. Not the same as quitting: whoever ran it may have more to do. */
    LastWindowClosed,

    /** Somebody asked to quit, through [AppWindows.quit] or the system's own way of asking. */
    Quit,
}
