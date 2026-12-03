package dev.hivens.pixelart

import kotlin.math.max
import kotlin.math.roundToInt

/**
 * The grid everything pixel-art is drawn on: a window [ART_HEIGHT] art pixels tall whatever its size, each art pixel a
 * square of [scaleFor] screen pixels, so the scene and the interface over it share one grid.
 */
object PixelGrid {
    /** How many art pixels tall a window is drawn. */
    const val ART_HEIGHT: Int = 228

    /** Screen pixels to an art pixel for a window [heightPx] tall: a taller window gets bigger art pixels, never fewer than two. */
    fun scaleFor(heightPx: Int): Int = max(2, (heightPx / ART_HEIGHT.toFloat()).roundToInt())

    private val BAYER = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)

    /** The ordered-dither threshold at [x], [y], from 0 below 1: a 4 by 4 Bayer matrix. */
    fun bayer(x: Int, y: Int): Float = BAYER[(y and 3) * 4 + (x and 3)] / 16f
}
