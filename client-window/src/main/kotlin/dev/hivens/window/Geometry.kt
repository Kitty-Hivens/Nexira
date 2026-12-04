package dev.hivens.window

import dev.hivens.platform.api.ScreenRect

// Window geometry is in PIXELS throughout this module, which is what the window contract reports and what everything
// above draws in. It used to be AWT user space, which was the Dp value 1:1 because the toolkit scaled the render and
// never the frame. Nothing scales a frame now, so a saved record from a build before this needs converting once, see
// SavedWindow.

/** A size in pixels. */
data class WindowSize(val width: Int, val height: Int)

/**
 * The size the window returns to when it stops filling the screen. Not what it opens at, see [initialWindowSize].
 */
val RESTORE_WINDOW_SIZE = WindowSize(1100, 720)

/**
 * The size the window is created at: the work area, whatever the desktop is.
 *
 * A scene draws one frame before the window is shown, sized to what was asked for. Ask for less than the window ends
 * up being and that frame covers only part of it, the rest staying raw surface until the next frame lands. Recorded
 * on Hyprland at 120 fps: asking for 1100x720 while the compositor tiled the window full-screen gave roughly 1.9
 * seconds of white around a correctly drawn corner. Asking for the work area gave none, on that desktop and on a
 * floating one.
 *
 * Hence no window-manager branch. A floating desktop maximises the window right after showing it, so the work area is
 * what it becomes; a tiling one assigns the frame itself, and the work area lands far closer to that than any
 * invented size. This is the size of a window that opens filling the screen. One left as a window opens at the frame
 * it was left with, see [openingFrame].
 *
 * [restore] is the size the window returns to, and the fallback for a work area the system has not answered yet. The
 * result is raised to [floor] on each axis, so a very small display, or a panel eating most of one, yields a window
 * that is still usable rather than one that is merely obedient.
 */
fun initialWindowSize(workArea: ScreenRect, restore: WindowSize, floor: WindowSize): WindowSize {
    if (workArea.width <= 0 || workArea.height <= 0) return restore
    return WindowSize(maxOf(workArea.width, floor.width), maxOf(workArea.height, floor.height))
}

/**
 * The frame a window gets when it stops filling the screen: [restore], centred on the work area it was restored on,
 * and never more than 80% of it on either axis, so a small screen still gets a window that visibly is not maximised.
 */
fun restoredBounds(workArea: ScreenRect, restore: WindowSize): ScreenRect {
    val w = minOf(restore.width, (workArea.width * RESTORE_CAP_FRACTION).toInt())
    val h = minOf(restore.height, (workArea.height * RESTORE_CAP_FRACTION).toInt())
    return ScreenRect(workArea.x + (workArea.width - w) / 2, workArea.y + (workArea.height - h) / 2, w, h)
}

private const val RESTORE_CAP_FRACTION = 0.8f

/**
 * Cuts a design-intent smallest size down to a safe fraction of the screen the window is on, so a small laptop does
 * not end up with a minimum the person cannot actually shrink the window to.
 *
 * The launcher's layout stops working below roughly 960 by 600, which is the intent the caller passes. Where the
 * screen is smaller than that on either axis, the intent is cut to [maxScreenFraction] of it, leaving room to drag
 * the window's edges.
 *
 * A smallest size is a request like any other: a window manager that lays out windows itself ignores it, in which
 * case this still runs cheaply and harmlessly.
 */
fun computeSafeWindowMinSize(
    designWidthPx: Int,
    designHeightPx: Int,
    screen: WindowSize,
    maxScreenFraction: Float = 0.9f,
): WindowSize = WindowSize(
    minOf(designWidthPx, (screen.width * maxScreenFraction).toInt()),
    minOf(designHeightPx, (screen.height * maxScreenFraction).toInt()),
)

/** Whether ([px], [py]) is inside this rectangle, its right and bottom edges outside it. */
internal fun ScreenRect.contains(px: Int, py: Int): Boolean =
    px >= x && px < x + width && py >= y && py < y + height

/** Whether [other] sits wholly inside this rectangle. */
internal fun ScreenRect.contains(other: ScreenRect): Boolean =
    other.x >= x && other.y >= y && other.x + other.width <= x + width && other.y + other.height <= y + height
