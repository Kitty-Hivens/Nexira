package dev.hivens.window.sdl

import dev.hivens.window.api.FrameArea
import dev.hivens.window.api.FramePart
import dev.hivens.window.api.FrameRole
import dev.hivens.window.api.WindowAllows

/** What the window manager is told is at a point of a window. The edges and corners resize it from there. */
internal enum class WindowRegion { Content, Drag, Top, Bottom, Left, Right, TopLeft, TopRight, BottomLeft, BottomRight }

/**
 * Where a window whose content draws its frame can be grabbed, for the windowing system to ask before a press reaches
 * anything drawn. Written from whatever lays the content out, read inside the pump, so a change publishes a fresh snapshot
 * rather than changing what a reader may be holding.
 */
internal class FrameRegions {
    private class Snapshot(val drags: List<FrameArea>, val keeps: List<FrameArea>)

    @Volatile private var snapshot = Snapshot(emptyList(), emptyList())
    private val parts = LinkedHashMap<String, FramePart>()

    fun put(part: FramePart) = synchronized(this) {
        if (part.area == null) parts.remove(part.id) else parts[part.id] = part
        fun of(role: FrameRole) = parts.values.filter { it.role == role }.mapNotNull { it.area }
        snapshot = Snapshot(of(FrameRole.Drag), of(FrameRole.Keeps))
    }

    /**
     * What is at [x], [y] of a window [width] by [height] pixels, whose edges answer in a band [grip] wide.
     *
     * Edges and corners first: a corner is also inside the bar along the top, and somebody grabbing it means the corner.
     * They answer only while the window can be resized and is not [filling] the screen, where there is no edge to pull.
     * A bar drags only where nothing drawn takes the press ([takesPress]), which is asked last and only inside a bar: on
     * Windows this runs at every move of the pointer.
     */
    fun at(x: Int, y: Int, width: Int, height: Int, grip: Int, allows: WindowAllows, filling: Boolean, takesPress: (Float, Float) -> Boolean): WindowRegion {
        if (allows.resizable && !filling && grip > 0 && width > 0 && height > 0) {
            val left = x < grip
            val right = x >= width - grip
            val top = y < grip
            val bottom = y >= height - grip
            when {
                top && left -> return WindowRegion.TopLeft
                top && right -> return WindowRegion.TopRight
                bottom && left -> return WindowRegion.BottomLeft
                bottom && right -> return WindowRegion.BottomRight
                top -> return WindowRegion.Top
                bottom -> return WindowRegion.Bottom
                left -> return WindowRegion.Left
                right -> return WindowRegion.Right
            }
        }
        val now = snapshot
        val fx = x.toFloat()
        val fy = y.toFloat()
        val dragged = allows.movable && now.drags.any { it.holds(fx, fy) } && now.keeps.none { it.holds(fx, fy) } && !takesPress(fx, fy)
        return if (dragged) WindowRegion.Drag else WindowRegion.Content
    }
}

private fun FrameArea.holds(x: Float, y: Float): Boolean = x >= left && x < right && y >= top && y < bottom
