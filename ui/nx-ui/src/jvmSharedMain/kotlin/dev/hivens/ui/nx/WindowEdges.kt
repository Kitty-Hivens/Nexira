package dev.hivens.ui.nx

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp

/**
 * What the system keeps for itself at each edge of the window: the bars and the keyboard. A part that runs to an edge
 * draws its plane under it and pads what it holds by it. All zero on a desktop window.
 */
@Immutable
data class WindowEdges(val top: Dp, val bottom: Dp, val start: Dp, val end: Dp)

@Composable
fun rememberWindowEdges(): WindowEdges {
    val direction = LocalLayoutDirection.current
    // The bars and the keyboard, not the cutout: a phone held sideways reports its camera as a band the
    // height of the screen, and keeping content out of all of it left a margin on one side alone.
    val padding = WindowInsets.systemBars.union(WindowInsets.ime).asPaddingValues()
    return WindowEdges(
        top = padding.calculateTopPadding(),
        bottom = padding.calculateBottomPadding(),
        start = padding.calculateStartPadding(direction),
        end = padding.calculateEndPadding(direction),
    )
}

/**
 * Asks the system to leave swipes in this area to the app. Where the system keeps an edge for its own gestures, going
 * back say, a swipe that starts there is its. It honours a limited height per edge, so this belongs on a catch and not
 * on a whole edge.
 */
fun Modifier.keepsEdgeSwipes(): Modifier = this.systemGestureExcluded()

internal expect fun Modifier.systemGestureExcluded(): Modifier
