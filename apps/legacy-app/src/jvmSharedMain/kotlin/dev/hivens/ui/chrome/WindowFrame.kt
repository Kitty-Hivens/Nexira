package dev.hivens.ui.chrome

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier

/**
 * The pieces a desktop host draws a window's own frame with: its caption buttons, and
 * the drag lane, which on Windows tells the system's frame where the caption is
 * rather than moving the window itself. Whether the window wears its own frame is
 * not here: that is [dev.hivens.widget.api.WindowState.ownFrame], which a reader asks
 * before it puts any of these up. A phone, and a freeform window on a phone, has its
 * frame drawn by the system, so there are no pieces to draw and no frame here.
 */
interface WindowFrame {
    /** Moves between maximised and restored. */
    fun toggleMaximize()

    /** The minimise, maximise and close buttons. */
    @Composable
    fun Controls()

    /** Makes the region this modifier is on drag the window, a double click toggling maximise. */
    fun Modifier.dragArea(): Modifier

    /**
     * Keeps clicks on this element inside a [dragArea] for the element, where the
     * system decides what a press on the window does before the app sees it.
     */
    fun Modifier.dragExclusion(): Modifier = this
}

/** The host's frame pieces for the window drawn in, or null where the host has none to offer. */
val LocalWindowFrame = staticCompositionLocalOf<WindowFrame?> { null }
