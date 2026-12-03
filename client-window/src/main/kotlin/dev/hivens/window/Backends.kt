package dev.hivens.window

import dev.hivens.core.platform.OS
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.awt.Frame

/**
 * The part of [WindowHost] that differs per system: whose word the window's
 * maximised state is, what the window manager allows, and who moves and resizes
 * the window when the user drags it.
 */
internal interface Backend : AutoCloseable {
    val actions: StateFlow<WindowActions>

    /** The caption the system's frame answers for, or null where the system draws no frame of the app's. */
    val captions: CaptionRegions?

    /** Whether the system's own frame moves and resizes the window (see [Win32Frame]). */
    val nativeFrame: Boolean

    /**
     * Starts listening. [report] hears whether the system says the window is
     * maximised, from whatever thread the system says it on. A backend that never
     * calls it leaves the frame's extended state as the answer.
     */
    fun start(report: (Boolean) -> Unit)

    /** Hands a drag of the caption to the window manager. False leaves it to the caller. */
    fun beginMove(): Boolean = false

    /** Hands a drag of [edge] to the window manager. False leaves it to the caller. */
    fun beginResize(edge: WindowEdge): Boolean = false

    override fun close() {}

    companion object {
        /**
         * The backend for this system. [customFrame] says the window is undecorated
         * and draws its own frame, and [allows] is what the window's config lets the
         * person do, which the backend hands to the system's frame and window manager.
         */
        fun choose(window: Frame, handle: Long, customFrame: Boolean, allows: WindowAllows): Backend = when {
            OS.isWindows && customFrame -> Win32Backend(window, handle, allows)
            OS.isWindows -> PlainBackend(WindowActions.Everything) { Win32Frame.applyAllows(handle, allows) }
            OS.isLinux && WindowManagerProbe.allowsCustomFrame -> X11Backend(handle, allows)
            // A window manager that declares no allowed actions promises nothing.
            OS.isLinux -> PlainBackend(WindowActions.Nothing)
            // macOS has no native layer here, so of the config only resizable reaches it, through AWT.
            else -> PlainBackend(WindowActions.Everything)
        }
    }
}

/**
 * Nothing but the frame: its extended state is the answer, and every drag is the
 * caller's. [onStart] runs once, when the window is taken over.
 */
internal class PlainBackend(actions: WindowActions, private val onStart: () -> Unit = {}) : Backend {
    override val actions: StateFlow<WindowActions> = MutableStateFlow(actions).asStateFlow()
    override val captions: CaptionRegions? = null
    override val nativeFrame = false
    override fun start(report: (Boolean) -> Unit) = onStart()
}

/**
 * Windows, with the app's own frame: the system's frame through [Win32Frame],
 * which also reports maximised from WM_SIZE. Where the frame cannot be put in,
 * the window keeps the drawn one and the frame's extended state is the answer.
 * Either way the window's style takes the caption buttons [allows] forbids away.
 */
internal class Win32Backend(private val window: Frame, private val handle: Long, private val allows: WindowAllows) : Backend {
    override val actions: StateFlow<WindowActions> = MutableStateFlow(WindowActions.Everything).asStateFlow()
    private val regions = CaptionRegions()
    override var nativeFrame = false
        private set
    override val captions: CaptionRegions? get() = regions.takeIf { nativeFrame }

    override fun start(report: (Boolean) -> Unit) {
        nativeFrame = Win32Frame.install(window, handle, regions, allows, report)
        if (!nativeFrame) Win32Frame.applyAllows(handle, allows)
    }
}

/**
 * X11 and XWayland under a window manager that declares what it allows: its
 * word on maximised and on the allowed actions, watched live, and drags handed
 * to it where it takes them (see [X11SystemDrag]). What [allows] forbids is
 * asked of the window manager through the window's Motif hints.
 */
internal class X11Backend(private val handle: Long, private val allows: WindowAllows) : Backend {
    private val fallback = MutableStateFlow(WindowActions.Everything).asStateFlow()
    private var watcher: X11Watcher? = null
    override val actions: StateFlow<WindowActions> get() = watcher?.actions ?: fallback
    override val captions: CaptionRegions? = null
    override val nativeFrame = false

    override fun start(report: (Boolean) -> Unit) {
        watcher = X11Watcher.start(handle, allows, report)
    }

    override fun beginMove(): Boolean = X11SystemDrag.begin(watcher?.clientWindow ?: 0L, X11SystemDrag.MOVE)

    override fun beginResize(edge: WindowEdge): Boolean = X11SystemDrag.begin(watcher?.clientWindow ?: 0L, edge.ewmh)

    override fun close() {
        watcher?.close()
    }
}
