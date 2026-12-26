package dev.hivens.toolkit.compose

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsOwner

/**
 * Where a window's interface takes a press of its own, read off the semantics its trees describe themselves in.
 *
 * Semantics is the one account Compose keeps of what each thing on screen does, whichever layer drew it and whichever
 * module wrote it: a button says it can be clicked, a field that it takes text, a slider that it takes a value. So the
 * question "is something pressable here" is answered from it rather than from a list every overlay has to join.
 *
 * Kept as a list of rectangles and thrown away whenever a tree says its semantics or its layout changed, because the
 * windowing system may ask at every move of the pointer and a tree is too large to walk that often. All of it runs on
 * the platform's thread, which is where the trees change and where the question is asked.
 *
 * What it cannot see is a control that takes the pointer without saying so in its semantics. That is a fault of the
 * control, for a screen reader as much as for this.
 */
internal class Pressables {

    private val owners = LinkedHashSet<SemanticsOwner>()

    /** What takes a press, in the window's pixels, or null until it is next asked for after a change. */
    private var areas: List<Rect>? = null

    fun appended(owner: SemanticsOwner) {
        owners += owner
        areas = null
    }

    fun removed(owner: SemanticsOwner) {
        owners -= owner
        areas = null
    }

    fun changed() {
        areas = null
    }

    /** The trees' semantics, the scene's own and one per layer over it. */
    val trees: Collection<SemanticsOwner> get() = owners

    /** Whether anything at [x], [y] takes a press. */
    fun at(x: Float, y: Float): Boolean {
        val known = areas ?: collect().also { areas = it }
        val point = Offset(x, y)
        return known.any { it.contains(point) }
    }

    private fun collect(): List<Rect> {
        val found = ArrayList<Rect>()
        // The unmerged tree, so a button inside a card that merges its children is still a button of its own.
        owners.forEach { owner -> collect(owner.unmergedRootSemanticsNode, found) }
        return found
    }

    private fun collect(node: SemanticsNode, into: MutableList<Rect>) {
        if (!node.layoutInfo.isPlaced) return
        if (PRESSED_BY.any { it in node.config }) into += node.boundsInWindow
        node.children.forEach { collect(it, into) }
    }

    private companion object {
        /** What a thing says it does when it answers a press of its own. */
        val PRESSED_BY = listOf(
            SemanticsActions.OnClick,
            SemanticsActions.OnLongClick,
            SemanticsActions.SetText,
            SemanticsActions.SetProgress,
            // A menu under which any press closes it, the bar of the window included.
            SemanticsActions.Dismiss,
        )
    }
}
