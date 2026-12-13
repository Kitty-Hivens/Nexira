package dev.hivens.ui.background

import dev.hivens.background.api.ScaleMode
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntOffset

// --- Shared transform helpers (single source of truth with CustomBackground) ---

/** Extra scale [AnimatedParallaxImage] applies for parallax headroom. */
fun parallaxScaleFor(intensity: Float): Float = 1f + intensity * 0.15f

/**
 * How far from the middle the wallpaper is pulled by a normalized (0..1) mouse position, as
 * a share of the room it has on each axis: half a window from the middle is the whole share.
 */
fun parallaxShareFor(mouse: Offset): Offset = Offset(0.5f - mouse.x, 0.5f - mouse.y)

/**
 * The pixels a [share] of the room comes to across [span] px of an axis at [intensity].
 *
 * A share of the window and not a fixed count of pixels: the room the headroom scale leaves
 * is itself a share of the window, so eighty pixels per unit of intensity was most of that
 * room on a small window and a fifth of it on a wide one. Measured across a 2545 px window,
 * the whole travel came to seventeen pixels, which is not movement anybody sees.
 *
 * It stops short of the room it has by a tenth, so a rounding cannot bring the edge of the
 * picture into the window.
 */
fun parallaxTranslationFor(share: Float, intensity: Float, span: Float): Float =
    share * (parallaxScaleFor(intensity) - 1f) * span * SHORT_OF_THE_EDGE

private const val SHORT_OF_THE_EDGE = 0.9f

/** The saturation slider's ColorFilter: -1 -> grayscale, 0 -> none (null), +1 ->
 *  oversaturated. Shared by the wallpaper draw and the frost slice. */
fun bgSaturationFilter(saturation: Float): ColorFilter? =
    saturation.takeIf { it != 0f }?.let {
        ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1f + it) })
    }

/** ScaleMode -> ContentScale, shared so the slice scales like the real image. */
fun bgContentScale(mode: ScaleMode): ContentScale = when (mode) {
    ScaleMode.COVER    -> ContentScale.Crop
    ScaleMode.CONTAIN  -> ContentScale.Fit
    ScaleMode.STRETCH  -> ContentScale.FillBounds
    ScaleMode.ORIGINAL -> ContentScale.None
    ScaleMode.TILE     -> ContentScale.None
}

/** Image alignment within its space, shared so the slice aligns like the real image. */
fun bgAlignment(alignX: Float, alignY: Float): Alignment =
    Alignment { size, space, _ ->
        IntOffset(
            ((space.width - size.width) * alignX).toInt(),
            ((space.height - size.height) * alignY).toInt(),
        )
    }
