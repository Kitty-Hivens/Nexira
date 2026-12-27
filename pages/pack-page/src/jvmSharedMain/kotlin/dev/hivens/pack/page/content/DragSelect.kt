package dev.hivens.pack.page.content

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds

/**
 * Hold a row to start selecting, keep holding and move to draw the run, tap to
 * pick one more once a selection is running.
 *
 * One gesture rather than a tap detector and a drag detector side by side. Both
 * would compete for the same press, and which of them consumed it would decide
 * whether a hold selected anything, a race whose outcome depends on timing the
 * user cannot see.
 *
 * What the drag draws is a RANGE anchored on the row the hold began on, not a
 * stripe painted along the path. Moving further grows it, moving back shrinks it
 * and gives those rows back, within the one gesture and without lifting a finger.
 * See [DragRange] for why that is neither of the two obvious rules.
 *
 * It lives on the list rather than on the rows because a drag has to be followed
 * across children, and a row only ever hears about itself.
 */
@Composable
internal fun Modifier.dragSelect(
    listState: LazyListState,
    /** Index -> the identity the caller tracks. Null for a row that is not there. */
    keyAt: (Int) -> String?,
    isSelected: (String) -> Boolean,
    setSelected: (String, Boolean) -> Unit,
    /** Whether a selection is already running, which is what makes a tap mean pick. */
    selecting: Boolean,
): Modifier = composed {
    val scope = rememberCoroutineScope()
    // Read through the latest composition, never keyed on. Keying on "is a
    // selection running" meant the first hold flipped that flag, Compose restarted
    // the block, and the drag was cancelled by its own first pick, so only the
    // second drag of a session appeared to work. Reading them this way also keeps
    // a long-lived gesture from acting on a stale set of what is already selected.
    val currentKeyAt by rememberUpdatedState(keyAt)
    val currentIsSelected by rememberUpdatedState(isSelected)
    val currentSetSelected by rememberUpdatedState(setSelected)
    val currentSelecting by rememberUpdatedState(selecting)

    pointerInput(listState) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var autoScroll: Job? = null

            // A press that lifts before the hold threshold is a tap. It picks only
            // while a selection is running: outside one it belongs to whatever the
            // row itself does with a click.
            //
            // Three endings, not two. waitForUpOrCancellation answers null when the
            // gesture is cancelled, which is what the list does when it takes the
            // drag to scroll, and reading that as a tap toggled the row the finger
            // started on while the person was only scrolling past it.
            var held = false
            val up = try {
                withTimeout(viewConfiguration.longPressTimeoutMillis) { waitForUpOrCancellation() }
            } catch (_: PointerEventTimeoutCancellationException) {
                held = true
                null
            }

            if (!held) {
                if (up != null && currentSelecting) {
                    tapRow(listState, down.position)?.let { index ->
                        currentKeyAt(index)?.let { key -> currentSetSelected(key, !currentIsSelected(key)) }
                    }
                }
                return@awaitEachGesture
            }

            // Held. The row under the finger anchors the range, and a drag always
            // adds: removing is a tap. Reading the direction off the anchor's own
            // state turned every hold inside a running selection into an erase,
            // because there the row under the finger is usually selected already,
            // and growing a selection meant scrolling past it to find a row that
            // was not.
            val anchor = dragRow(listState, down.position) ?: return@awaitEachGesture
            if (currentKeyAt(anchor) == null) return@awaitEachGesture
            val range = DragRange(anchor, paint = true)

            /** Applies what the range asks for, through the keys the caller tracks. */
            fun apply(changes: List<RowChange>) {
                for (change in changes) {
                    currentKeyAt(change.index)?.let { key -> currentSetSelected(key, change.selected) }
                }
            }

            apply(range.moveTo(anchor) { i -> currentKeyAt(i)?.let(currentIsSelected) ?: false })

            try {
                while (true) {
                    // Initial pass, so the movement is claimed before the list's
                    // own scroll sees it. On the main pass the scrollable has
                    // already taken the drag and turned it into scrolling, which
                    // is why holding and moving selected only the row it started
                    // on.
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    change.consume()

                    dragRow(listState, change.position)?.let { index ->
                        apply(range.moveTo(index) { i -> currentKeyAt(i)?.let(currentIsSelected) ?: false })
                    }

                    // Rows below the fold are still part of the run the user is
                    // drawing; without this the selection stops at the edge of what
                    // happens to be on screen.
                    autoScroll?.cancel()
                    autoScroll = edgeScroll(scope, listState, change.position, size.height)
                }
            } finally {
                autoScroll?.cancel()
            }
        }
    }
}

/** One row the gesture asks the caller to set, and what to set it to. */
internal data class RowChange(val index: Int, val selected: Boolean)

/**
 * The range one drag is drawing, and the only state the gesture keeps.
 *
 * Three rules are possible here and two of them are wrong, which is worth writing
 * down because each looks right in isolation.
 *
 * Toggling every row as it is crossed means dragging back over your own path
 * undoes it twice and the gesture lands where it started.
 *
 * Painting every row with one value, decided from the anchor, is stable under a
 * path drawn back over itself, and it was what this did. Its cost is that a drag
 * can only ever add or only ever remove: begun on an unselected row, nothing
 * comes off until the finger is lifted and a fresh hold is begun on a selected
 * one. That is the fault this class exists to remove.
 *
 * What is left, and what a phone does: the selection is the range from the anchor
 * to the row under the finger. Moving further grows it, moving back shrinks it,
 * and a row that leaves the range is given back exactly what it held before this
 * gesture touched it, which is why [before] is kept rather than inferred.
 */
internal class DragRange(private val anchor: Int, private val paint: Boolean) {

    /** What each row held before this gesture reached it, so leaving the range restores it. */
    private val before = HashMap<Int, Boolean>()

    /** The range as it stands, or null before the first move. */
    private var covered: IntRange? = null

    /**
     * Moves the range to end at [index] and answers the rows that have to change.
     * [wasSelected] is asked once per row, the first time the range reaches it.
     */
    fun moveTo(index: Int, wasSelected: (Int) -> Boolean): List<RowChange> {
        val wanted = between(anchor, index)
        val held = covered
        if (held == wanted) return emptyList()
        val changes = ArrayList<RowChange>()
        if (held != null) {
            for (i in held) if (i !in wanted) before[i]?.let { changes += RowChange(i, it) }
        }
        for (i in wanted) {
            if (held == null || i !in held) {
                // Asked once per row. The gesture is what changes what the caller
                // answers, so asking again would record this drag's own work as
                // what the row held before it.
                if (i !in before) before[i] = wasSelected(i)
                changes += RowChange(i, paint)
            }
        }
        covered = wanted
        return changes
    }
}

/**
 * Which row a DRAG has reached, decided by the row's MIDDLE and not by its edge.
 *
 * Taking the row whose bounds the pointer is inside reads as the obvious answer
 * and is not, for a drag: it hands a row over the instant the pointer touches its
 * first pixel, so a hand wavering on a boundary takes a row nobody aimed at and a
 * range drawn through it is a row longer than it looks.
 *
 * Nearest centre is the other obvious answer and is no better. For rows of one
 * height the nearest centre changes hands exactly at the edge between them, which
 * is the rule it was meant to replace, written a longer way.
 *
 * What is wanted is the last row whose centre the pointer has gone PAST. Moving
 * down, the next row joins when the pointer reaches its middle; moving up, the
 * last row leaves at the same line. One threshold per boundary, the same going
 * either way, so a hand resting on a boundary does not flicker between two rows.
 */
private fun dragRow(listState: LazyListState, position: Offset): Int? =
    rowPassed(listState.spans(), position.y)

/**
 * Which row a TAP landed on, which is a different question and gets a different
 * answer: the row the pointer is inside.
 *
 * A tap has no direction, so there is nothing for a midpoint to be a threshold
 * between. Deciding it the way a drag is decided means a tap on the upper half of
 * a row picks the row above it, which is what this did for one build and is wrong
 * by inspection. Measured by tapping a list and watching the row above light up.
 *
 * A pointer in the gap between two rows is inside neither, and answering nothing
 * there would drop the tap, so the nearest centre has it. Under the last row there is
 * room for what floats over the list, and a tap there is no row's.
 */
private fun tapRow(listState: LazyListState, position: Offset): Int? =
    rowUnder(listState.spans(), position.y)

private fun LazyListState.spans(): List<RowSpan> =
    layoutInfo.visibleItemsInfo.map { RowSpan(it.index, it.offset, it.size) }

/** One row of the list as this file needs it: where it sits and how tall it is. */
internal data class RowSpan(val index: Int, val offset: Int, val size: Int)

/**
 * The last row of [rows] whose centre is at or above [y], or the first row where
 * the pointer is above every centre. Null only where there are no rows at all.
 *
 * [rows] arrive in index order, which is how the list reports them, so the first
 * centre below the pointer ends the walk.
 */
internal fun rowPassed(rows: List<RowSpan>, y: Float): Int? {
    if (rows.isEmpty()) return null
    var answer = rows.first().index
    for (row in rows) {
        if (row.offset + row.size / 2f > y) break
        answer = row.index
    }
    return answer
}

/** The row of [rows] the pointer is inside, or the nearest centre where it is in a gap. Null under the last of them. */
internal fun rowUnder(rows: List<RowSpan>, y: Float): Int? {
    val last = rows.lastOrNull() ?: return null
    if (y >= last.offset + last.size) return null
    rows.firstOrNull { y >= it.offset && y < it.offset + it.size }?.let { return it.index }
    return rows.minByOrNull { abs(it.offset + it.size / 2f - y) }?.index
}

/** Every index from [from] to [to], whichever way round they arrived. */
internal fun between(from: Int, to: Int): IntRange = if (to >= from) from..to else to..from

/**
 * How hard to scroll for a pointer at [y] in a viewport [viewportHeight] tall:
 * negative towards the start, positive towards the end, zero away from both ends.
 *
 * Ramped rather than fixed. One speed is either too slow to cross a list of a
 * hundred mods or too fast to stop on the row you were aiming at, and which of
 * the two depends on the list, so neither value is right.
 */
internal fun edgeScrollRate(y: Float, viewportHeight: Int, band: Float = EDGE_BAND_PX): Float {
    if (viewportHeight <= 0 || band <= 0f) return 0f
    // A viewport shorter than two bands would have them overlap in the middle and
    // scroll in both directions at once; halve them so they meet and no more.
    val edge = minOf(band, viewportHeight / 2f)
    val fromTop = y
    val fromBottom = viewportHeight - y
    return when {
        fromTop < edge -> -(1f - (fromTop.coerceAtLeast(0f) / edge))
        fromBottom < edge -> (1f - (fromBottom.coerceAtLeast(0f) / edge))
        else -> 0f
    }
}

/** Runs [edgeScrollRate] until cancelled. Null when the pointer is away from both ends. */
private fun edgeScroll(
    scope: CoroutineScope,
    listState: LazyListState,
    position: Offset,
    viewportHeight: Int,
): Job? {
    val rate = edgeScrollRate(position.y, viewportHeight)
    if (abs(rate) < 0.01f) return null
    return scope.launch {
        while (isActive) {
            listState.scrollBy(rate * MAX_STEP_PX)
            delay(FRAME_MS.milliseconds)
        }
    }
}

/** How close to an end the pointer has to be before the list starts moving. */
private const val EDGE_BAND_PX = 96f

/** Pixels per frame at the very edge. */
private const val MAX_STEP_PX = 14f

private const val FRAME_MS = 16L
