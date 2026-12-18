package dev.hivens.window

import dev.hivens.platform.api.WindowVisibility
import dev.hivens.window.api.Window
import dev.hivens.window.api.WindowRegion
import dev.hivens.window.api.WindowState

/**
 * Where a window's own frame is, for the windowing system to ask before a press reaches anything drawn.
 *
 * This is what replaced a great deal of code. A window that draws its own frame used to move itself: a press on the
 * title bar was taken by the interface, the pointer was followed, and the window was put somewhere new on every step.
 * It lagged behind the cursor, it fought a tiling layout, and on Windows it needed the system's frame put back in by
 * hand to get the snap gestures. Now the interface only SAYS where its frame is, once, and the window manager carries
 * the move and the resize out itself, the way it does for a window it drew the frame for.
 *
 * Written from whatever lays the interface out as it moves, read from inside the pump, so every change publishes a
 * fresh snapshot rather than changing what a reader may be holding. Coordinates are the window's own pixels.
 */
class FrameRegions {

    /** A rectangle in the window's pixels, its right and bottom edges outside it. */
    data class Area(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        fun contains(x: Float, y: Float): Boolean = x >= left && x < right && y >= top && y < bottom
    }

    private class Snapshot(val captions: List<Area>, val exclusions: List<Area>)

    @Volatile private var snapshot = Snapshot(emptyList(), emptyList())
    private val captions = LinkedHashMap<Any, Area>()
    private val exclusions = LinkedHashMap<Any, Area>()

    /**
     * Records [bounds] under [key] as somewhere the window is dragged by, or as an exclusion inside one, and forgets
     * the key with a null.
     *
     * An exclusion is what sits IN the bar and keeps its own presses: a button, a menu, a field. Without them the
     * window manager would take every press in the bar and the bar's own contents would never be clicked.
     */
    fun put(key: Any, bounds: Area?, exclusion: Boolean) = synchronized(this) {
        val map = if (exclusion) exclusions else captions
        if (bounds == null) map.remove(key) else map[key] = bounds
        snapshot = Snapshot(captions.values.toList(), exclusions.values.toList())
    }

    /** Forgets everything, for a window whose frame is being taken down. */
    fun clear() = synchronized(this) {
        captions.clear()
        exclusions.clear()
        snapshot = Snapshot(emptyList(), emptyList())
    }

    /**
     * What is at [x], [y] of a window [width] by [height] pixels.
     *
     * Edges and corners first, because a corner is also inside the bar that runs along the top and the person
     * grabbing a corner means the corner. They answer only while the window can be resized at all and is not filling
     * the screen: a maximised window has no edges to pull, and offering them would let a drag fight the state.
     *
     * [grip] is how wide the band along each edge is, in pixels, so it is the caller that decides how forgiving the
     * window is rather than this.
     *
     * [takesPress] says whether the interface takes a press at a point, whatever drew it. A bar is dragged by only
     * where nothing drawn takes the press: anything laid over the bar by another layer or another module keeps its
     * presses without having to say so, which on a floating window manager is the difference between a button and a
     * stretch of the title bar.
     */
    fun at(
        x: Int,
        y: Int,
        width: Int,
        height: Int,
        grip: Int,
        resizable: Boolean,
        filling: Boolean,
        takesPress: (x: Float, y: Float) -> Boolean = { _, _ -> false },
    ): WindowRegion {
        if (resizable && !filling && grip > 0 && width > 0 && height > 0) {
            val left = x < grip
            val right = x >= width - grip
            val top = y < grip
            val bottom = y >= height - grip
            val edge = when {
                top && left -> WindowRegion.TopLeft
                top && right -> WindowRegion.TopRight
                bottom && left -> WindowRegion.BottomLeft
                bottom && right -> WindowRegion.BottomRight
                top -> WindowRegion.Top
                bottom -> WindowRegion.Bottom
                left -> WindowRegion.Left
                right -> WindowRegion.Right
                else -> null
            }
            if (edge != null) return edge
        }
        val at = snapshot
        val fx = x.toFloat()
        val fy = y.toFloat()
        // The interface is asked last and only inside a bar: on Windows this is asked at every move of the pointer.
        val dragged = at.captions.any { it.contains(fx, fy) } &&
            at.exclusions.none { it.contains(fx, fy) } &&
            !takesPress(fx, fy)
        return if (dragged) WindowRegion.Drag else WindowRegion.Content
    }
}

/**
 * Tells [window] where its own frame is, reading what the window is at the moment the system asks, and asking
 * [takesPress] whether the interface takes a press at a point before calling it a part of the bar.
 *
 * Read at the moment of the ask rather than kept in step, because the system asks inside the pump and the window's
 * state is already there to be read: a copy of it here would be a second thing to keep right and a chance for the two
 * to disagree about a window halfway through a resize.
 *
 * [grip] is the width of the band along each edge, in the window's pixels. A window that draws no frame of its own
 * passes nothing of this and is never asked.
 */
fun Window.useFrameRegions(regions: FrameRegions, grip: Int, takesPress: (x: Float, y: Float) -> Boolean = { _, _ -> false }) {
    hitTest { x, y ->
        val now: WindowState = state.value
        regions.at(
            x = x,
            y = y,
            width = now.width,
            height = now.height,
            grip = grip,
            resizable = now.allows.resizable,
            filling = now.visibility == WindowVisibility.Maximized || now.visibility == WindowVisibility.Fullscreen,
            takesPress = takesPress,
        )
    }
}
