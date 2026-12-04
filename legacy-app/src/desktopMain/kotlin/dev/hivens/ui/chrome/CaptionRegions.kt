package dev.hivens.ui.chrome

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import dev.hivens.window.FrameRegions

/**
 * Marks this element's bounds as a place a press moves the window by, for as long as it is composed.
 *
 * Says where, rather than doing anything. The window manager asks before the press reaches anything drawn and carries
 * the move out itself, with its own snapping and its own layout, which is what a window following the pointer by hand
 * never managed.
 */
fun Modifier.captionRegion(regions: FrameRegions?): Modifier = trackIn(regions, exclusion = false)

/** Marks this element's bounds as keeping its own presses inside a [captionRegion]: a button, a menu, a field. */
fun Modifier.captionExclusion(regions: FrameRegions?): Modifier = trackIn(regions, exclusion = true)

private fun Modifier.trackIn(regions: FrameRegions?, exclusion: Boolean): Modifier {
    if (regions == null) return this
    return composed {
        val key = remember { Any() }
        DisposableEffect(regions, key) { onDispose { regions.put(key, null, exclusion) } }
        onGloballyPositioned {
            val b = it.boundsInWindow()
            regions.put(key, FrameRegions.Area(b.left, b.top, b.right, b.bottom), exclusion)
        }
    }
}
