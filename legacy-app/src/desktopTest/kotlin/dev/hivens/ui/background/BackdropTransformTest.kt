package dev.hivens.ui.background

import dev.hivens.background.api.ScaleMode
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The wallpaper transform helpers: scale mode, alignment, saturation and the
 * parallax pair. One reader left now that the frost blurs the canvas beneath it
 * rather than reproducing the wallpaper, but they decide where every pixel of the
 * background lands, so they are worth pinning.
 */
class BackdropTransformTest {

    private fun near(expected: Float, actual: Float) =
        assertTrue(abs(expected - actual) < 1e-4f, "expected ~$expected but was $actual")

    @Test
    fun parallaxScaleAddsHeadroom() {
        near(1f, parallaxScaleFor(0f))
        near(1.15f, parallaxScaleFor(1f))
    }

    @Test
    fun parallaxShareIsZeroAtCenter() {
        assertEquals(Offset.Zero, parallaxShareFor(Offset(0.5f, 0.5f)))
    }

    @Test
    fun parallaxShareSignsAwayFromCursor() {
        // Cursor at top-left -> image pushed down-right (positive x, ... y by formula).
        val share = parallaxShareFor(Offset(0f, 1f))
        near(0.5f, share.x)
        near(-0.5f, share.y)
    }

    @Test
    fun parallaxTranslationFillsTheRoomTheScaleLeaves() {
        // At full intensity the scale leaves 7.5 per cent of the span on each side, and the
        // pointer at an edge spends nine tenths of it.
        near(0.0675f * 2000f, parallaxTranslationFor(0.5f, 1f, 2000f))
        near(-0.0675f * 2000f, parallaxTranslationFor(-0.5f, 1f, 2000f))
    }

    @Test
    fun parallaxTranslationZeroWhenDisabled() {
        near(0f, parallaxTranslationFor(0.5f, 0f, 2000f))
    }

    @Test
    fun scaleModeMapsToContentScale() {
        assertEquals(ContentScale.Crop, bgContentScale(ScaleMode.COVER))
        assertEquals(ContentScale.Fit, bgContentScale(ScaleMode.CONTAIN))
        assertEquals(ContentScale.FillBounds, bgContentScale(ScaleMode.STRETCH))
        assertEquals(ContentScale.None, bgContentScale(ScaleMode.ORIGINAL))
        assertEquals(ContentScale.None, bgContentScale(ScaleMode.TILE))
    }

    @Test
    fun alignmentPlacesByFraction() {
        val center = bgAlignment(0.5f, 0.5f).align(IntSize(100, 100), IntSize(300, 300), LayoutDirection.Ltr)
        assertEquals(100, center.x) // (300 - 100) * 0.5
        assertEquals(100, center.y)
        val topLeft = bgAlignment(0f, 0f).align(IntSize(100, 100), IntSize(300, 300), LayoutDirection.Ltr)
        assertEquals(0, topLeft.x)
        assertEquals(0, topLeft.y)
        val bottomRight = bgAlignment(1f, 1f).align(IntSize(100, 100), IntSize(300, 300), LayoutDirection.Ltr)
        assertEquals(200, bottomRight.x)
        assertEquals(200, bottomRight.y)
    }
}
