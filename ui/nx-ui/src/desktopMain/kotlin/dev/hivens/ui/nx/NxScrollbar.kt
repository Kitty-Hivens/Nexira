package dev.hivens.ui.nx

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.HorizontalScrollbar
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.v2.ScrollbarAdapter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hivens.look.shape.api.Shape
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.theme.NxInk

// One look for every list bar (Rule 0). Geometry and the 40%/75% textSecondary mix
// match the console's hand-tuned bar; the only addition here is the idle fade. (The
// console still builds its own style inline -- folding it onto this primitive is the
// follow-up that makes the shared look enforced rather than merely copied.)
private val Thickness = 8.dp
private val MinLength = 24.dp
private const val IdleFadeDelayMs  = 600   // browser-like pause before the bar idles out
private const val FadeInMs         = 120
private const val FadeOutMs        = 400
private const val HoverCrossfadeMs = 250   // thumb unhover->hover, matches the console bar

/**
 * Auto-hiding vertical scrollbar. Idle it is fully faded out; while [revealed] it fades
 * in, then idles back out after a short pause -- the way a browser overlay bar behaves.
 *
 * [revealed] is the caller's composed "show it" signal, typically
 * `hovered || listState.isScrollInProgress`. It stays out of here on purpose so the bar
 * is agnostic to the scrollable's state type (LazyListState, ScrollState, ...); the
 * container owns the hover source, the state owns the scroll flag.
 */
@Composable
fun NxVerticalScrollbar(
    adapter: ScrollbarAdapter,
    revealed: Boolean,
    modifier: Modifier = Modifier,
) = VerticalScrollbar(adapter = adapter, modifier = modifier, style = autoHideStyle(revealed))

@Composable
actual fun NxVerticalScrollbar(state: ScrollState, revealed: Boolean, modifier: Modifier) =
    NxVerticalScrollbar(adapter = rememberScrollbarAdapter(state), revealed = revealed, modifier = modifier)

@Composable
actual fun NxVerticalScrollbar(state: LazyListState, revealed: Boolean, modifier: Modifier) =
    NxVerticalScrollbar(adapter = rememberScrollbarAdapter(state), revealed = revealed, modifier = modifier)

@Composable
actual fun NxVerticalScrollbar(state: LazyGridState, revealed: Boolean, modifier: Modifier) =
    NxVerticalScrollbar(adapter = rememberScrollbarAdapter(state), revealed = revealed, modifier = modifier)

@Composable
actual fun NxHorizontalScrollbar(state: ScrollState, revealed: Boolean, modifier: Modifier) =
    NxHorizontalScrollbar(adapter = rememberScrollbarAdapter(state), revealed = revealed, modifier = modifier)

/** [NxVerticalScrollbar] laid along the bottom edge, for content that scrolls sideways. */
@Composable
fun NxHorizontalScrollbar(
    adapter: ScrollbarAdapter,
    revealed: Boolean,
    modifier: Modifier = Modifier,
) = HorizontalScrollbar(adapter = adapter, modifier = modifier, style = autoHideStyle(revealed))

@Composable
private fun autoHideStyle(revealed: Boolean): ScrollbarStyle {
    val base  = NxInk.quiet
    // Reveal fades in at once; hiding waits out the idle pause, then fades. The corner
    // is the look's scrollbar thumb.
    val alpha by animateFloatAsState(
        targetValue   = if (revealed) 1f else 0f,
        // Duration and curve come from the fade role; the idle pause before
        // hiding is UX pacing rather than motion, so it is not scaled with it.
        animationSpec = Motion.fade.of(delayMs = if (revealed) 0 else IdleFadeDelayMs),
        label = "nxScrollbarAlpha",
    )
    return ScrollbarStyle(
        minimalHeight       = MinLength,
        thickness           = Thickness,
        shape               = Shape.thumb,
        hoverDurationMillis = Motion.colorShift.durationMs,
        unhoverColor        = base.copy(alpha = 0.40f * alpha),
        hoverColor          = base.copy(alpha = 0.75f * alpha),
    )
}
