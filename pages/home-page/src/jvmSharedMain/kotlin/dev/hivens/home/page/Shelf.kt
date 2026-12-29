package dev.hivens.home.page

import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/** How far the arrows of a shelf move it, in cards. */
private const val ARROW = 3

/** Moves the shelf [cards] cards on, or back where it is less than none. */
internal suspend fun ScrollableState.turn(cards: Int) {
    when (this) {
        is LazyListState -> animateScrollToItem((firstVisibleItemIndex + cards).coerceAtLeast(0))
        is ScrollState -> animateScrollBy(viewportSize * if (cards < 0) -0.7f else 0.7f)
        else -> Unit
    }
}

internal suspend fun ScrollableState.turnOn() = turn(ARROW)

internal suspend fun ScrollableState.turnBack() = turn(-ARROW)

/**
 * A shelf the mouse drags sideways and lets fly, as a finger does. Around what scrolls by [state] and not in it: what
 * scrolls takes a finger itself and lets the mouse go by, so nothing is moved twice.
 *
 * Not the framework's own drag, which takes the mouse for dragging as soon as it has moved at all, so a click with a hand
 * that is not quite still would pick nothing. Up to [DRAG_FROM] a press is a click on the card under it, and past that it is
 * none.
 */
@Composable
internal fun Modifier.draggedByMouse(state: ScrollableState): Modifier {
    val fling = ScrollableDefaults.flingBehavior()
    val scope = rememberCoroutineScope()
    return pointerInput(state, fling, scope) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (down.type != PointerType.Mouse || !currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture
            // A press catches a shelf that is still moving, as a finger's does.
            if (state.isScrollInProgress) {
                val _ = scope.launch { state.stopScroll() }
            }
            val speed = VelocityTracker().apply { addPointerInputChange(down) }
            var drag: ShelfDrag? = null
            try {
                while (true) {
                    // Before the cards see it, so that a move taken here ends the press on one of them.
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                    speed.addPointerInputChange(change)
                    val on = drag
                    if (!change.pressed) {
                        if (on != null) {
                            change.consume()
                            on.leftWith = -speed.calculateVelocity().x
                        }
                        break
                    }
                    if (on != null) {
                        val _ = on.way.trySend(-change.positionChange().x)
                        change.consume()
                    } else if (abs(change.position.x - down.position.x) > DRAG_FROM.toPx()) {
                        val begun = ShelfDrag()
                        drag = begun
                        val _ = begun.way.trySend(down.position.x - change.position.x)
                        val _ = scope.launch { begun.run(state, fling) }
                        change.consume()
                    }
                }
            } finally {
                val _ = drag?.way?.close()
            }
        }
    }
}

/**
 * A drag of the mouse as one scroll of the shelf from its start to its end, so whatever moved the shelf before stops and
 * the shelf counts as scrolled however slow the hand is.
 */
private class ShelfDrag {
    val way = Channel<Float>(Channel.UNLIMITED)
    var leftWith = 0f

    /** Follows [way] until it is closed and lets the shelf fly at [leftWith]. The flight gives way to any other scroll. */
    suspend fun run(state: ScrollableState, fling: FlingBehavior) {
        state.scroll(MutatePriority.UserInput) { for (delta in way) { val _ = scrollBy(delta) } }
        state.scroll { with(fling) { val _ = performFling(leftWith) } }
    }
}

/** How far the mouse goes with its button down before that is a drag. */
private val DRAG_FROM = 8.dp
