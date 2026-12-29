package dev.hivens.pack.page

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.job

/**
 * How far the header of the page is folded by what scrolls under it. Scrolling down folds it before the list moves, and
 * scrolling up opens it once the list is at its top.
 */
@Stable
internal class HeaderFold : NestedScrollConnection {
    private var by by mutableFloatStateOf(0f)

    /** How many pixels there are to fold. */
    var range by mutableFloatStateOf(0f)

    /** Whether it stands folded until it is asked for, whatever scrolls under it. */
    var held by mutableStateOf(false)

    /** How many of them are folded. A window made smaller leaves fewer than were taken. */
    val pixels: Float get() = by.coerceIn(0f, range)

    /** 0 open, 1 folded. */
    val share: Float get() = if (range <= 0f) 1f else pixels / range

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
        if (available.y < 0f) {
            opening?.cancel()
            take(available.y)
        } else {
            Offset.Zero
        }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        if (available.y > 0f && !held) take(available.y) else Offset.Zero

    private var opening: Job? = null

    /** Opens the header, or does nothing while it opens already. Scrolling down stops it where it is. */
    suspend fun open(spec: AnimationSpec<Float>) {
        if (pixels == 0f || opening?.isActive == true) return
        coroutineScope {
            opening = coroutineContext.job
            animate(pixels, 0f, animationSpec = spec) { value, _ -> by = value }
        }
    }

    /** Folds the header, for a section that has nothing to scroll it with or takes its scrolling itself. */
    suspend fun fold(spec: AnimationSpec<Float>) {
        opening?.cancel()
        animate(pixels, range, animationSpec = spec) { value, _ -> by = value }
    }

    private fun take(y: Float): Offset {
        val before = pixels
        by = (before - y).coerceIn(0f, range)
        return Offset(0f, before - by)
    }
}

/**
 * Opens [fold] with [open] on a turn of the wheel upwards that nothing under the pointer took. A list at its top leaves
 * such a turn alone and tells no [NestedScrollConnection] of it, so the fold itself never hears of one.
 */
internal fun Modifier.unfoldsByWheel(fold: HeaderFold, open: () -> Unit): Modifier = pointerInput(fold) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()
            if (event.type != PointerEventType.Scroll || fold.pixels == 0f || fold.held) continue
            val turn = event.changes.first()
            if (!turn.isConsumed && turn.scrollDelta.y < 0f) {
                turn.consume()
                open()
            }
        }
    }
}
