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

    /**
     * Asks to sit at [x], [y] in the desktop's coordinates, which run across every screen.
     *
     * A request, like [resize]: a window manager that places windows itself, which every tiling one does, will put
     * it where it decides and [state] will say so. Asking is still right, because the ones that do honour it are the
     * ones a person arranged their desktop on.
     */
    fun move(x: Int, y: Int)

    /**
     * The picture the desktop shows for this window, in its bar, its switcher and its dock.
     *
     * Raw pixels rather than a file or an image type: a contract that named one would name whatever decodes it, and
     * the one thing every windowing system agrees on is a rectangle of pixels. Whoever opens a window has an icon
     * already decoded, because it drew it.
     */
    fun icon(icon: WindowIcon?)

    /** Asks the window to stand as [visibility]. Refused silently by a window manager that does not allow it. */
    fun show(visibility: WindowVisibility)

    /** Brings the window in front of the others and gives it the keyboard, where the system allows asking. */
    fun raise()

    /** The title the desktop shows for this window. */
    fun title(title: String)

    /**
     * Says what sits where, so the window manager can move and resize a window that draws its own frame. Null, the
     * default, means the whole window is content.
     *
     * Asked by the system at the moment of a press, BEFORE the press reaches anything that draws, and the system
     * then carries out the move or the resize itself. Not "start a drag now", which is the shape this contract first
     * had and no windowing system offers: a drag run by hand, moving the window as the pointer moves, lags behind
     * the cursor and fights a tiling layout. The call happens on the platform's thread inside the pump, so it
     * answers from what it already knows and asks nothing.
     */
    fun hitTest(test: WindowHitTest?)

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

/** Answers what is at a point of a window, in the window's own pixels. See [Window.hitTest]. */
fun interface WindowHitTest {
    fun at(x: Int, y: Int): WindowRegion
}

/** What a point of a window is, as far as the window manager is concerned. */
enum class WindowRegion {
    /** Ordinary content: the press goes on to whatever is drawn there. */
    Content,

    /** Dragging here moves the window, the way a title bar does. */
    Drag,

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
    /**
     * Where it opens, in the desktop's coordinates, or null to let the system choose.
     *
     * Null is not the same as (0, 0): the first is "put it wherever you put windows", which is what a first run
     * wants, and the second is the top left corner of the leftmost screen. A launcher opening where it was left last
     * time passes what it saved; one that never ran passes null.
     */
    val x: Int? = null,
    val y: Int? = null,
    val resizable: Boolean = true,
    val chrome: WindowChrome = WindowChrome.System,
    val visibility: WindowVisibility = WindowVisibility.Normal,
    val surface: WindowSurface = WindowSurface.None,
    /**
     * Whether what is drawn may be see-through where it is not painted.
     *
     * Asked at creation because no windowing system adds it afterwards, the same reason [surface] is asked here. On
     * Wayland it is only an alpha channel in the surface, which the protocol obliges every compositor to carry;
     * on X11 it needs a compositing manager and a 32-bit visual, and without them the clear part comes out black.
     * That was the whole reason it was once put aside, and the move off XWayland is what removes it.
     */
    val transparent: Boolean = false,
    /** The picture the desktop shows for it, or none. See [Window.icon]. */
    val icon: WindowIcon? = null,
)

/**
 * A picture for a window, as pixels.
 *
 * [argb] holds [width] times [height] pixels, row by row from the top, each one alpha, red, green and blue packed
 * into an Int in that order, which is what every toolkit here already has in hand. A size other than that is refused
 * rather than drawn wrong.
 */
data class WindowIcon(val width: Int, val height: Int, val argb: IntArray) {
    init {
        require(width > 0 && height > 0) { "an icon of ${width}x$height has no pixels" }
        require(argb.size == width * height) { "an icon of ${width}x$height wants ${width * height} pixels, got ${argb.size}" }
    }

    // An array compares by identity, so the generated equals would call two identical icons different. Written out
    // because an icon is a value: a window asked to wear the one it is already wearing must not flicker.
    override fun equals(other: Any?): Boolean =
        this === other || (other is WindowIcon && width == other.width && height == other.height && argb.contentEquals(other.argb))

    override fun hashCode(): Int = (width * 31 + height) * 31 + argb.contentHashCode()
}

/**
 * What kind of graphics surface the window has to be able to carry.
 *
 * Asked when the window is made and never after, because the windowing systems underneath decide it at creation and
 * none of them lets it be added later. This is why a window says anything about drawing at all: whoever opens a
 * window has to know what will draw into it, and a drawing target made for a window that cannot carry its kind of
 * surface fails at the first frame with nothing useful to say.
 *
 * A kind, not a library. The contract names no graphics API of anybody's, only which family of them the window must
 * be ready for, which every windowing system asks in its own words.
 */
enum class WindowSurface {
    /** Nothing draws into it through a GPU, which is what a window used only as a container is. */
    None,
    OpenGL,
    Vulkan,
    Metal,
}

/** Who draws the frame round a window. */
enum class WindowChrome {
    /** The desktop draws it: a title bar and borders the person's system decides. */
    System,

    /** Nobody does. The interface draws whatever frame it wants and says where that frame is with [Window.hitTest]. */
    None,
}

/** Opens windows. The one thing above the platform that may, so the platform's pump always knows about them. */
interface Windows {
    /** Opens a window as [spec] asks, or throws with what the windowing system said. */
    fun open(spec: WindowSpec): Window

    /** The windows open now, in the order they were opened. */
    val all: StateFlow<List<Window>>
}
