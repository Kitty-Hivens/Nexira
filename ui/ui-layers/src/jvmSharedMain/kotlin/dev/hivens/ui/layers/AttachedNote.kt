package dev.hivens.ui.layers

import androidx.compose.ui.Modifier
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo

/**
 * Tells [note] whether this place in the tree is attached, as it attaches and as it leaves.
 *
 * Hung beside a `focusRequester` the host owns, because Compose answers a request on a requester
 * whose node has gone with a warning and a false, and offers no way to ask first. A requester
 * handed back after the layer it belonged to closed is the ordinary case, not a fault, so the
 * order that gives the focus back asks this note before it asks the requester, the way
 * [layerTrigger] asks its own node.
 */
internal fun Modifier.noteAttached(note: (Boolean) -> Unit): Modifier = this then AttachedNoteElement(note)

private class AttachedNoteElement(private val note: (Boolean) -> Unit) : ModifierNodeElement<AttachedNoteNode>() {
    override fun create(): AttachedNoteNode = AttachedNoteNode(note)

    override fun update(node: AttachedNoteNode) {
        node.note = note
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "noteAttached"
    }

    override fun equals(other: Any?): Boolean = other is AttachedNoteElement && other.note === note

    override fun hashCode(): Int = System.identityHashCode(note)
}

private class AttachedNoteNode(var note: (Boolean) -> Unit) : Modifier.Node() {
    override fun onAttach() = note(true)

    override fun onDetach() = note(false)
}
