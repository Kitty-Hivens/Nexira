package dev.hivens.raster.api

import kotlin.math.roundToInt

/** Width and height in pixels. */
data class RasterSize(val width: Int, val height: Int) {
    /** A Long, since a hostile header can declare more pixels than an Int holds. */
    val pixels: Long get() = width.toLong() * height
}

/**
 * Limits for an untrusted picture, checked before decoding. [maxPixels] is 4096 by 4096, the largest skin there is, which
 * decodes to 64 MiB.
 *
 * One constructor overload per default, so a module compiled against these two limits keeps working when a third is
 * added.
 */
data class RasterLimits @JvmOverloads constructor(
    val maxPixels: Long = 4096L * 4096L,
    val maxSourceBytes: Long = 32L * 1024 * 1024,
) {
    companion object {
        /** The limits every caller uses so far. */
        val Default: RasterLimits = RasterLimits()
    }
}

/**
 * A decoded picture: [width] by [height] pixels, RGBA8888, STRAIGHT (not premultiplied) alpha, rows without padding
 * (`width * 4` bytes per row).
 */
class Raster(
    val width: Int,
    val height: Int,
    val pixels: ByteArray,
) {
    init {
        require(width > 0 && height > 0) { "a raster of ${width}x$height has no pixels" }
        require(pixels.size.toLong() == width.toLong() * height * 4) {
            "a ${width}x$height raster is ${width.toLong() * height * 4} bytes of RGBA, not ${pixels.size}"
        }
    }

    val size: RasterSize get() = RasterSize(width, height)
}

/** One ARGB Int per pixel, alpha in the top byte, straight alpha. The layout of a window icon. */
fun Raster.toArgb(): IntArray = IntArray(width * height) { i ->
    val o = i * 4
    val r = pixels[o].toInt() and 0xFF
    val g = pixels[o + 1].toInt() and 0xFF
    val b = pixels[o + 2].toInt() and 0xFF
    val a = pixels[o + 3].toInt() and 0xFF
    (a shl 24) or (r shl 16) or (g shl 8) or b
}

/** Turned clockwise by [degrees], a multiple of 90. */
fun Raster.turned(degrees: Int): Raster {
    val turn = ((degrees % 360) + 360) % 360
    if (turn == 0) return this
    val sideways = turn % 180 != 0
    val turnedWidth = if (sideways) height else width
    val out = ByteArray(pixels.size)
    for (y in 0 until height) {
        for (x in 0 until width) {
            val toX = when (turn) { 90 -> height - 1 - y; 180 -> width - 1 - x; else -> y }
            val toY = when (turn) { 90 -> x; 180 -> height - 1 - y; else -> width - 1 - x }
            pixels.copyInto(out, (toY * turnedWidth + toX) * 4, (y * width + x) * 4, (y * width + x) * 4 + 4)
        }
    }
    return Raster(turnedWidth, if (sideways) width else height, out)
}

/** Colours nearer to each other than this, of 255, are one to the eye. */
private const val FLAT = 24

/** Whether it is all about one colour, judged by a grid of its pixels: a frame of black, with nothing on it to know a video by. */
fun Raster.isFlat(): Boolean {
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

/** The alpha at [x], [y], 0 to 255. */
fun Raster.alphaAt(x: Int, y: Int): Int = pixels[(y * width + x) * 4 + 3].toInt() and 0xFF

/** The size that fits a [maxEdge] square with the ratio kept, never larger, at least 1 per side. 0 or less: no bound. */
fun RasterSize.fitInto(maxEdge: Int): RasterSize {
    if (maxEdge <= 0 || (width <= maxEdge && height <= maxEdge)) return this
    val scale = minOf(maxEdge.toDouble() / width, maxEdge.toDouble() / height)
    return RasterSize(
        maxOf(1, (width * scale).roundToInt()),
        maxOf(1, (height * scale).roundToInt()),
    )
}
