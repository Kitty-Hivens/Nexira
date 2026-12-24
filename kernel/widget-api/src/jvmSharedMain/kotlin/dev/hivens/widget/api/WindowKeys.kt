package dev.hivens.widget.api

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import dev.hivens.scope.CommandKey
import dev.hivens.widget.model.CompositionName
import dev.hivens.services.ScopeLevel
import dev.hivens.scope.SourceKey

/**
 * Window-level keys: the state and input of the window a widget is drawn in, and the commands it accepts. Provided by
 * whoever opened the window. A command the window does not support is absent, and a widget that needs it is disabled.
 * A command the window manager does not permit at the moment does nothing.
 */
object WindowKeys {
    /** Changes only through the commands below. */
    val State = SourceKey<WindowState>("window.state", ScopeLevel.Window)

    /**
     * Input that no focused element consumed: keys, the side buttons of the pointer, presses on empty space, the system
     * back action. Absent where the host delivers no input.
     */
    val Input = SourceKey<WindowInput>("window.input", ScopeLevel.Window)

    /**
     * Pointer position over the window content, in dp from the top left. Reported over all content, including a
     * background drawn under everything else. Null while the pointer is outside the window and after a touch ends.
     */
    val Pointer = SourceKey<Offset?>("window.pointer", ScopeLevel.Window)

    /** Does nothing where [WindowCapabilities.maximize] is false. */
    val Maximize = CommandKey<Unit>("window.maximize", ScopeLevel.Window)

    /** Does nothing where [WindowCapabilities.minimize] is false. */
    val Minimize = CommandKey<Unit>("window.minimize", ScopeLevel.Window)

    /** Restores a minimized window, and returns a maximized one to its normal size. */
    val Restore = CommandKey<Unit>("window.restore", ScopeLevel.Window)

    /** A host may hide its main window instead. */
    val Close = CommandKey<Unit>("window.close", ScopeLevel.Window)

    /**
     * Declares a region of a module-drawn frame. The windowing system checks these regions before a press reaches the
     * content and performs the move or resize itself, so the window snaps to edges and follows the layout of the window
     * manager.
     *
     * Send it again when the layout changes. A null [FramePart.bounds] removes the region. Dragging moves the window
     * only where [WindowCapabilities.move] is true. Resize edges work only where resizing is permitted and the window
     * is not fullscreen. The window applies these rules, not the module.
     */
    val Frame = CommandKey<FramePart>("window.frame", ScopeLevel.Window)
}

/**
 * App-level keys for compositions shown in windows of their own, apart from the start window. Every host answers them.
 * App level, because a window outlives what opened it.
 */
object AppWindowKeys {
    /** Compositions currently shown in a window of their own, opened by [Show]. */
    val Open = SourceKey<Set<CompositionName>>("windows.open")

    /**
     * Shows a composition in a window of its own, or raises the window it is already in. Does nothing for a composition
     * the document does not have. A host with one window, such as a phone, shows it over that window.
     */
    val Show = CommandKey<CompositionName>("windows.show")

    val Close = CommandKey<CompositionName>("windows.close")
}

/**
 * The state of a window. Updated when the platform reports a change, never on a widget's request.
 *
 * - [width], [height]: size in dp.
 * - [allowed]: what the window config allows, reduced to what the window manager permits.
 * - [ownFrameAllowed]: the window manager lets the client draw the frame, so a config without a system frame is
 *   honoured.
 * - [ownFrame]: the window uses a frame drawn by its widgets. True when the config asks for it and it is allowed.
 * - [framesItself]: the host can make windows with a frame of their own. False on a phone, where the window fills the
 *   screen.
 *
 * [ownFrame] and [ownFrameAllowed] are fixed when the window is created. A config change applies when the window is
 * created again.
 */
data class WindowState(
    val width: Int,
    val height: Int,
    val maximized: Boolean,
    val minimized: Boolean,
    val focused: Boolean,
    val allowed: WindowCapabilities,
    val ownFrame: Boolean = false,
    val ownFrameAllowed: Boolean = false,
    val framesItself: Boolean = false,
) {
    companion object {
        /** The state the palette and the editor use to draw a widget that reads the window. */
        val Sample = WindowState(width = 1280, height = 800, maximized = false, minimized = false, focused = true, allowed = WindowCapabilities.Everything, ownFrame = true, ownFrameAllowed = true, framesItself = true)

        /** The state before the platform has reported the window. */
        val Unknown = WindowState(width = 0, height = 0, maximized = false, minimized = false, focused = false, allowed = WindowCapabilities.Nothing)
    }
}

/**
 * The actions the window manager permits on a window, as it declares them. A module-drawn frame shows a caption button,
 * a drag region or a resize edge only for a permitted action.
 *
 * Sources: on Wayland, `xdg_toplevel.wm_capabilities` for maximize and minimize, while move and resize are always
 * available. On X11, EWMH `_NET_WM_ALLOWED_ACTIONS`, per window and subject to change. On Windows and macOS, every
 * action. A window manager that declares nothing gets [Nothing].
 */
data class WindowCapabilities(
    val move: Boolean,
    val resize: Boolean,
    val maximize: Boolean,
    val minimize: Boolean,
) {
    val any: Boolean get() = move || resize || maximize || minimize

    companion object {
        val Everything = WindowCapabilities(move = true, resize = true, maximize = true, minimize = true)
        val Nothing = WindowCapabilities(move = false, resize = false, maximize = false, minimize = false)
    }
}

/**
 * A region of a module-drawn frame, in window pixels from the top left.
 *
 * [id] identifies the sender, so the region can be moved or removed with a null [bounds]. The window keeps only the
 * latest region per id. A region the module does not remove stays draggable until the frame itself is removed.
 */
data class FramePart(val id: String, val bounds: Rect?, val role: FrameRole = FrameRole.Drag)

/** What a [FramePart] is. */
enum class FrameRole {
    /** Dragging here moves the window, as on a title bar. */
    Drag,

    /**
     * A control inside a drag region that receives its own presses: a button, a menu, a field. Without it the window
     * manager takes every press in the region, and the control cannot be clicked.
     */
    Keeps,
}
