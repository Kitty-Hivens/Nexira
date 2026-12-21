package dev.hivens.window.api

import dev.hivens.platform.api.WindowHandle
import dev.hivens.platform.api.WindowVisibility
import kotlinx.coroutines.flow.StateFlow
import java.util.ServiceLoader

/**
 * An open window and the commands it accepts. Events about it come from [dev.hivens.platform.api.Platform]. What is
 * drawn in it is another contract.
 *
 * Two coordinate spaces:
 * - desktop units: [resize], [minimumSize], [move], and the size and position in [WindowSpec] and [WindowState.x],
 *   [WindowState.y];
 * - pixels: the size in [WindowState], [WindowHitTest] and pointer positions.
 *
 * They are equal at scale 1. [WindowState.scale] converts between them. A number added here is in the space of what
 * it is compared with.
 */
interface Window {

    /** The handle platform events carry for this window. */
    val handle: WindowHandle

    /** The state the windowing system last reported. */
    val state: StateFlow<WindowState>

    /** Requests a size, in desktop units. The window manager may give another, reported in [state] in pixels. */
    fun resize(width: Int, height: Int)

    /**
     * Requests a position, in desktop coordinates. A window manager that places windows itself may ignore it, and
     * [state] reports the real position.
     */
    fun move(x: Int, y: Int)

    /** Sets the icon the desktop shows for this window in its bar, switcher and dock. Null keeps the current one. */
    fun icon(icon: WindowIcon?)

    /**
     * Requests the actions the user may take on the window. The windowing system may allow less.
     * [WindowState.allows] reports what is actually allowed.
     */
    fun allow(allows: WindowAllows)

    /** Sets the minimum size, in desktop units. Zero on an axis sets no minimum there. */
    fun minimumSize(width: Int, height: Int)

    /** Requests [visibility]. A window manager that does not allow it ignores the request. */
    fun show(visibility: WindowVisibility)

    /**
     * Shows or hides the window without closing it. Separate from [show]: a window hidden while maximized comes back
     * maximized. Its content stays alive while hidden.
     */
    fun visible(visible: Boolean)

    /** Brings the window to the front and gives it keyboard focus, where the system allows it. */
    fun raise()

    fun title(title: String)

    /**
     * Sets the regions of a frame the window draws itself, so the window manager can move and resize the window.
     * Null, the default, makes the whole window content.
     *
     * The system calls [test] on each press, before the press reaches the content, and then performs the move or
     * resize itself. The call runs on the platform's thread inside the pump: answer from known state, without
     * blocking.
     */
    fun hitTest(test: WindowHitTest?)

    /** Closes the window and releases its resources. The platform reports nothing about it afterwards. */
    fun close()
}

/**
 * The state of a window.
 *
 * - [width], [height]: size in pixels. Divide by [scale] for desktop units.
 * - [x], [y]: position in desktop coordinates.
 * - [scale]: pixels per desktop unit.
 * - [visible]: whether the window is shown at all, apart from [visibility]. See [Window.visible].
 * - [display]: the [dev.hivens.platform.api.Display.id] the window is on, or null before the system reports it.
 * - [allows]: the actions actually allowed: what was requested, reduced to what the windowing system permits.
 */
data class WindowState(
    val width: Int = 0,
    val height: Int = 0,
    val x: Int = 0,
    val y: Int = 0,
    val visibility: WindowVisibility = WindowVisibility.Normal,
    val visible: Boolean = true,
    val focused: Boolean = false,
    val scale: Float = 1f,
    val display: Long? = null,
    val allows: WindowAllows = WindowAllows(),
)

/**
 * Actions the user may take on a window. [movable] is false where the compositor places every window itself, so a
 * frame drawn by the window offers no drag region there.
 */
data class WindowAllows(
    val resizable: Boolean = true,
    val maximizable: Boolean = true,
    val minimizable: Boolean = true,
    val movable: Boolean = true,
)

/** The region at a point of a window, in window pixels. See [Window.hitTest]. */
fun interface WindowHitTest {
    fun at(x: Int, y: Int): WindowRegion
}

/** A region of a window, for the window manager. The edge and corner values resize the window from there. */
enum class WindowRegion {
    /** Content: the press goes to what is drawn there. */
    Content,

    /** Dragging here moves the window, as on a title bar. */
    Drag,

    Top, Bottom, Left, Right,
    TopLeft, TopRight, BottomLeft, BottomRight,
}

/**
 * What a window is opened with. Sizes and positions are in desktop units.
 *
 * - [minWidth], [minHeight]: see [Window.minimumSize].
 * - [x], [y]: the position, or null to let the system place the window. Null is not (0, 0), the corner of the
 *   leftmost display.
 * - [allows]: the initial actions, changed later with [Window.allow].
 * - [chrome]: whether the desktop or the window draws the frame. Fixed at creation.
 * - [visible]: false opens the window hidden, for example for a start in the tray, without a flash.
 * - [surface]: the graphics surface the window must carry. Fixed at creation.
 * - [transparent]: unpainted areas are see-through. Fixed at creation. On X11 it needs a compositing manager and a
 *   32-bit visual, otherwise they are black.
 * - [icon]: see [Window.icon].
 */
data class WindowSpec(
    val title: String = "",
    val width: Int = 1280,
    val height: Int = 720,
    val minWidth: Int = 0,
    val minHeight: Int = 0,
    val x: Int? = null,
    val y: Int? = null,
    val allows: WindowAllows = WindowAllows(),
    val chrome: WindowChrome = WindowChrome.System,
    val visibility: WindowVisibility = WindowVisibility.Normal,
    val visible: Boolean = true,
    val surface: WindowSurface = WindowSurface.None,
    val transparent: Boolean = false,
    val icon: WindowIcon? = null,
)

/** A window icon: [width] by [height] pixels in [argb], rows from the top, one ARGB Int per pixel, straight alpha. */
data class WindowIcon(val width: Int, val height: Int, val argb: IntArray) {
    init {
        require(width > 0 && height > 0) { "an icon of ${width}x$height has no pixels" }
        require(argb.size == width * height) { "an icon of ${width}x$height wants ${width * height} pixels, got ${argb.size}" }
    }

    // Compares the pixels: an array compares by identity, and setting the same icon again must not flicker.
    override fun equals(other: Any?): Boolean =
        this === other || (other is WindowIcon && width == other.width && height == other.height && argb.contentEquals(other.argb))

    override fun hashCode(): Int = (width * 31 + height) * 31 + argb.contentHashCode()
}

/**
 * The kind of graphics surface a window must carry. Set at creation: no windowing system adds it later, and a drawing
 * target for another kind fails at the first frame.
 */
enum class WindowSurface {
    /** No GPU surface. */
    None,
    OpenGL,
    Vulkan,
    Metal,
}

/** Who draws the window frame. */
enum class WindowChrome {
    /** The desktop draws the title bar and borders. */
    System,

    /** The window draws its own frame and declares it with [Window.hitTest]. */
    None,
}

/** Opens windows. Every window is opened here, so the platform's pump knows all of them. */
interface Windows {
    /** Opens a window. Throws with the windowing system's error on failure. */
    fun open(spec: WindowSpec): Window

    /** The open windows, in the order they were opened. */
    val all: StateFlow<List<Window>>

    companion object {

        /**
         * The provider on the class path, registered as a service of this interface. Access it on the platform's
         * thread: the provider is created on first access and may call the windowing system then. Throws where no
         * provider is present.
         */
        val found: Windows by lazy {
            ServiceLoader.load(Windows::class.java, Windows::class.java.classLoader).firstOrNull()
                ?: error("Nothing answers nexira.window on the class path: the assembly brought nothing that opens windows")
        }
    }
}
