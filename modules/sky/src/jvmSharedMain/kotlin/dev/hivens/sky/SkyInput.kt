package dev.hivens.sky

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.IntSize

/**
 * What the sky shown at the moment does with the pointer: the night's stars or the day's islands put their handling
 * here, and the sky's root hands it the pointer. [hand] says whether the pointer is over something that opens.
 */
internal class SkyHands {
    var move: (Offset?) -> Unit = {}
    var press: (Offset) -> Boolean = { false }
    var release: (Offset) -> Unit = {}
}

/**
 * The sky's pointer, shared with whatever lies under the sky: the sky notes where the pointer is and takes a press
 * only when [press] says it lands on something of the sky's. Every other press goes on through, so the sun behind
 * can still be taken in hand. [release] hears the end of a press the sky took.
 */
internal fun Modifier.skyPointer(
    move: (Offset?) -> Unit,
    press: (Offset) -> Boolean,
    release: (Offset) -> Unit,
): Modifier = this then SkyPointerElement(move, press, release)

private class SkyPointerElement(
    val move: (Offset?) -> Unit,
    val press: (Offset) -> Boolean,
    val release: (Offset) -> Unit,
) : ModifierNodeElement<SkyPointerNode>() {
    override fun create() = SkyPointerNode(move, press, release)

    override fun update(node: SkyPointerNode) {
        node.move = move
        node.press = press
        node.release = release
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "skyPointer"
    }

    override fun equals(other: Any?) = other is SkyPointerElement && other.move === move && other.press === press && other.release === release

    override fun hashCode() = System.identityHashCode(move) * 31 + System.identityHashCode(press)
}

private class SkyPointerNode(
    var move: (Offset?) -> Unit,
    var press: (Offset) -> Boolean,
    var release: (Offset) -> Unit,
) : Modifier.Node(), PointerInputModifierNode {
    private var holding = false

    override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
        val change = pointerEvent.changes.firstOrNull() ?: return
        // A press is decided on the way in, before the scene beside the sky hears it on the main pass: one the sky
        // takes reaches the scene already taken.
        if (pass == PointerEventPass.Initial) {
            if (pointerEvent.type == PointerEventType.Press && !change.isConsumed && press(change.position)) {
                holding = true
                change.consume()
            }
            return
        }
        if (pass != PointerEventPass.Main) return
        when (pointerEvent.type) {
            PointerEventType.Exit -> move(null)
            // While a press the sky did not take is held, something else is being dragged, the sun say: the sky
            // does not light up under it.
            PointerEventType.Move, PointerEventType.Enter -> move(if (change.pressed && !holding) null else change.position)
            PointerEventType.Release -> if (holding) {
                holding = false
                change.consume()
                release(change.position)
            }
        }
    }

    override fun onCancelPointerInput() {
        holding = false
        move(null)
    }

    // The sky is laid over the scene, and the scene still hears the pointer under it. Siblings only: this has to sit
    // on the sky's outermost element, beside the scene.
    override fun sharePointerInputWithSiblings() = true
}
