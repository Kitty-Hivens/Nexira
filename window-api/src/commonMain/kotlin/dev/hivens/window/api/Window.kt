package dev.hivens.window.api

import dev.hivens.platform.api.WindowHandle
import dev.hivens.platform.api.WindowVisibility
import kotlinx.coroutines.flow.StateFlow

/**
 * A window as a thing that is held and commanded, which is the other half of what [dev.hivens.platform.api.Platform]
 * reports. The platform says what happened to a window; this says what a window is and what may be asked of it.
 *
 * A window outlives what it shows. Nothing here says anything about what is drawn in it, which belongs to whatever
 * draws, nor about who may close it, which belongs to whoever opened it.
 */
interface Window {

    /** What the platform calls this window when it reports about it. */
    val handle: WindowHandle

    /** What the window is right now, as the windowing system last said. */
    val state: StateFlow<WindowState>

    /** Asks for a size in pixels. A window manager may give another, and [state] says what it gave. */
    fun resize(width: Int, height: Int)

    /** Asks the window to stand as [visibility]. Refused silently by a window manager that does not allow it. */
    fun show(visibility: WindowVisibility)

    /** Brings the window in front of the others and gives it the keyboard, where the system allows asking. */
    fun raise()

    /** The title the desktop shows for this window. */
    fun title(title: String)

    /**
     * Starts a move or a resize the window manager carries out, the way dragging a title bar does.
     *
     * A window that draws its own frame has no title bar the system knows, so dragging one is this: the drag is
     * handed to the window manager at the press, and it moves the window from there. Doing it by hand, moving the
     * window as the pointer moves, is what makes a dragged window lag behind the cursor and fight a tiling layout.
     */
    fun beginSystemDrag(edge: WindowEdge)

    /** Closes the window and lets go of what the system gave it. The platform reports nothing afterwards. */
    fun close()
}

/**
 * What a window is at a moment: its size in pixels, where it is, how it stands, whether it has the keyboard, and
 * how many pixels it draws per logical unit.
 *
 * In pixels, not in the desktop's logical units, because everything above draws in pixels and a scale that changes
 * under a window would otherwise silently change what a layout means.
 */
data class WindowState(
    val width: Int = 0,
    val height: Int = 0,
    val x: Int = 0,
    val y: Int = 0,
    val visibility: WindowVisibility = WindowVisibility.Normal,
    val focused: Boolean = false,
    val scale: Float = 1f,
)

/** Which edge or corner a system drag works on, or the whole window for a move. */
enum class WindowEdge {
    Move,
    Top, Bottom, Left, Right,
    TopLeft, TopRight, BottomLeft, BottomRight,
}

/**
 * What a window is asked for when it is made.
 *
 * [chrome] is the one question that decides whether the desktop draws a frame round it or the interface draws its
 * own. It belongs here and nowhere else: not a setting, not a capability handed out, but what whoever opens the
 * window says, since a frame cannot be put on after the fact without the window flashing.
 */
data class WindowSpec(
    val title: String = "",
    val width: Int = 1280,
    val height: Int = 720,
    val minWidth: Int = 0,
    val minHeight: Int = 0,
    val resizable: Boolean = true,
    val chrome: WindowChrome = WindowChrome.System,
    val visibility: WindowVisibility = WindowVisibility.Normal,
)

/** Who draws the frame round a window. */
enum class WindowChrome {
    /** The desktop draws it: a title bar and borders the person's system decides. */
    System,

    /** Nobody does. The interface draws whatever frame it wants and asks for drags with [Window.beginSystemDrag]. */
    None,
}

/** Opens windows. The one thing above the platform that may, so the platform's pump always knows about them. */
interface Windows {
    /** Opens a window as [spec] asks, or throws with what the windowing system said. */
    fun open(spec: WindowSpec): Window

    /** The windows open now, in the order they were opened. */
    val all: StateFlow<List<Window>>
}
