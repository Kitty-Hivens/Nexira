package dev.hivens.pack.page

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource

/**
 * How far the header of the page is folded by what scrolls under it. Scrolling down folds it before the list moves, and
 * scrolling up opens it once the list is at its top.
 */
@Stable
internal class HeaderFold : NestedScrollConnection {
    private var by by mutableFloatStateOf(0f)

    /** How many pixels there are to fold. */
    var range by mutableFloatStateOf(0f)

    /** How many of them are folded. A window made smaller leaves fewer than were taken. */
    val pixels: Float get() = by.coerceIn(0f, range)

    /** 0 open, 1 folded. */
    val share: Float get() = if (range <= 0f) 1f else pixels / range

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
        if (available.y < 0f) take(available.y) else Offset.Zero

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        if (available.y > 0f) take(available.y) else Offset.Zero

    suspend fun open(spec: AnimationSpec<Float>) {
        if (pixels > 0f) animate(pixels, 0f, animationSpec = spec) { value, _ -> by = value }
    }

    private fun take(y: Float): Offset {
        val before = pixels
        by = (before - y).coerceIn(0f, range)
        return Offset(0f, before - by)
    }
}
