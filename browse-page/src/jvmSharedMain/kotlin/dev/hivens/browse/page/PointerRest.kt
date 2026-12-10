package dev.hivens.browse.page

import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import kotlinx.coroutines.delay

/**
 * Calls [onRest] once the pointer has stood here for a moment.
 *
 * For work worth starting before a click and cheap to have wasted when none comes: a card's
 * page read ahead of being opened. The wait is what tells a card the reader stopped on from
 * the dozen a pointer crosses on its way there, and it is short enough that the hand's own
 * travel is the head start.
 *
 * Only the first rest of each hover calls it, so a pointer that settles, drifts a pixel and
 * settles again asks once.
 */
@Composable
internal fun Modifier.onPointerRest(onRest: () -> Unit): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val rest by rememberUpdatedState(onRest)
    LaunchedEffect(hovered) {
        if (!hovered) return@LaunchedEffect
        delay(DWELL_MS)
        rest()
    }
    return hoverable(interaction)
}

/** How long the pointer stands before it counts as stopped. A sweep across a list is faster than this. */
private const val DWELL_MS = 110L
