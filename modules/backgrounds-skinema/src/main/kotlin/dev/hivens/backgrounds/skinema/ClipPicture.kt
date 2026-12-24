package dev.hivens.backgrounds.skinema

import dev.hivens.playback.api.Picture
import dev.hivens.raster.api.Raster
import dev.hivens.raster.api.Rasters
import dev.hivens.raster.api.fitInto

/** A card's cover and the desktop's own are no larger. */
private const val EDGE = 512

/** Colours nearer to each other than this, of 255, are one to the eye. */
private const val FLAT = 24

/**
 * A frame as the cover of its clip, turned the way it is seen by [turn] degrees, or null for a frame that says nothing: a clip
 * often begins on black, and the next one asked may show something.
 */
internal fun pictureOf(frame: Raster, turn: Int, codec: Rasters? = Rasters.found): Picture? {
    if (codec == null || frame.isFlat()) return null
    val small = codec.scaled(frame, frame.size.fitInto(EDGE)) ?: return null
    return codec.encodePng(small.turned(turn))?.let(::Picture)
}

/** Whether every pixel is about the same colour, by a grid of them. */
private fun Raster.isFlat(): Boolean {
    val low = IntArray(3) { 255 }
    val high = IntArray(3)
    for (y in 0 until height step maxOf(1, height / 32)) {
        for (x in 0 until width step maxOf(1, width / 32)) {
            for (c in 0..2) {
                val value = pixels[(y * width + x) * 4 + c].toInt() and 0xFF
                low[c] = minOf(low[c], value)
                high[c] = maxOf(high[c], value)
            }
        }
    }
    return (0..2).all { high[it] - low[it] < FLAT }
}

/** Clockwise by quarter turns. */
private fun Raster.turned(degrees: Int): Raster {
    val turn = ((degrees % 360) + 360) % 360
    if (turn == 0) return this
    val sideways = turn % 180 != 0
    val turnedWidth = if (sideways) height else width
    val out = ByteArray(pixels.size)
    for (y in 0 until height) {
        for (x in 0 until width) {
            val (toX, toY) = when (turn) {
                90 -> height - 1 - y to x
                180 -> width - 1 - x to height - 1 - y
                else -> y to width - 1 - x
            }
            pixels.copyInto(out, (toY * turnedWidth + toX) * 4, (y * width + x) * 4, (y * width + x) * 4 + 4)
        }
    }
    return Raster(turnedWidth, if (sideways) width else height, out)
}
