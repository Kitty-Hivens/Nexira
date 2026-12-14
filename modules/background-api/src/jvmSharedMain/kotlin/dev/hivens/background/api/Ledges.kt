package dev.hivens.background.api

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import java.util.concurrent.ConcurrentHashMap

/** Something standing in front of the background whose top a source may let things settle on: [id] keeps it apart from the rest. */
data class Ledge(val id: Any, val bounds: Rect)

/**
 * Where an interface keeps its [Ledge]s for the background to read: the host makes one per window, hands
 * [ledges] to the background through [BackgroundFrame.ledges], and its interface marks what stands with [ledge].
 */
class LedgeBoard {
    private val placed = ConcurrentHashMap<Any, Rect>()

    /** Every ledge as last laid out. */
    fun ledges(): List<Ledge> = placed.map { (id, bounds) -> Ledge(id, bounds) }

    internal fun place(id: Any, bounds: Rect) {
        if (bounds.width <= 0f || bounds.height <= 0f) placed.remove(id) else placed[id] = bounds
    }

    internal fun remove(id: Any) {
        placed.remove(id)
    }
}

/**
 * Marks this element as a ledge on [board] under [id]: its bounds in the window, kept as it moves, gone when it
 * leaves the composition.
 */
fun Modifier.ledge(board: LedgeBoard, id: Any): Modifier = this then LedgeElement(board, id)

private data class LedgeElement(val board: LedgeBoard, val id: Any) : ModifierNodeElement<LedgeNode>() {
    override fun create() = LedgeNode(board, id)

    override fun update(node: LedgeNode) {
        if (node.board !== board || node.id != id) {
            node.board.remove(node.id)
            node.board = board
            node.id = id
        }
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "ledge"
    }
}

private class LedgeNode(var board: LedgeBoard, var id: Any) : Modifier.Node(), GlobalPositionAwareModifierNode {
    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        board.place(id, if (coordinates.isAttached) coordinates.boundsInWindow() else Rect.Zero)
    }

    override fun onDetach() {
        board.remove(id)
    }
}
