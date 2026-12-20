package dev.hivens.raster.api

import kotlin.math.roundToInt

/** The width and height of a picture in pixels, as its header declares them. */
data class RasterSize(val width: Int, val height: Int) {
    /** The pixel count, as a Long because a hostile header can declare more than an Int holds. */
    val pixels: Long get() = width.toLong() * height
}

/**
 * What an untrusted picture is held to before it is decoded.
 *
 * A picture arrives from a mod archive or a download, so its header is not trusted. A small file can declare a
 * raster of hundreds of millions of pixels, and decoding it allocates all of them. The codec reads the size
 * from the header first and refuses a picture over [maxPixels] without decoding it.
 *
 * The constructor has overloads for each default, so that a module compiled against these two limits keeps
 * calling the constructor it was built against when a third limit is added.
 */
data class RasterLimits @JvmOverloads constructor(
    /** The most pixels a picture may declare. 16 million is a 4000 by 4000 picture. */
    val maxPixels: Long = 16_000_000L,
    /** The most bytes an encoded picture may be. */
    val maxSourceBytes: Long = 32L * 1024 * 1024,
) {
    companion object {
        /** The limits every caller uses so far. */
        val Default: RasterLimits = RasterLimits()
    }
}

/**
 * A decoded picture: [width] by [height] pixels in [pixels].
 *
 * The layout is RGBA8888: one byte per channel in the order red, green, blue, alpha, rows one after another with
 * no padding, so a row is `width * 4` bytes and the whole is `width * height * 4` bytes. The colour is NOT
 * premultiplied by the alpha (straight alpha).
 *
 * Straight alpha because both readers so far need it that way: PNG stores straight alpha, and a window icon is
 * handed to the windowing system as straight ARGB. Premultiplied data given to either darkens every
 * semi-transparent pixel, which shows as a grey edge and nothing else, so the layout is stated in full.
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

    /** The size of this raster. */
    val size: RasterSize get() = RasterSize(width, height)
}

/**
 * The pixels of [this] as one Int per pixel in ARGB order (alpha in the top byte), straight alpha, rows one after
 * another. This is the layout a window icon is given in.
 */
fun Raster.toArgb(): IntArray = IntArray(width * height) { i ->
    val o = i * 4
    val r = pixels[o].toInt() and 0xFF
    val g = pixels[o + 1].toInt() and 0xFF
    val b = pixels[o + 2].toInt() and 0xFF
    val a = pixels[o + 3].toInt() and 0xFF
    (a shl 24) or (r shl 16) or (g shl 8) or b
}

/** The alpha of the pixel at [x] and [y], 0 to 255. */
fun Raster.alphaAt(x: Int, y: Int): Int = pixels[(y * width + x) * 4 + 3].toInt() and 0xFF

/**
 * The size that fits [this] into a square of [maxEdge] pixels with the ratio kept, never larger than [this].
 * Each side is at least one pixel. A [maxEdge] of zero or less means no bound and answers [this].
 */
fun RasterSize.fitInto(maxEdge: Int): RasterSize {
    if (maxEdge <= 0 || (width <= maxEdge && height <= maxEdge)) return this
    val scale = minOf(maxEdge.toDouble() / width, maxEdge.toDouble() / height)
    return RasterSize(
        maxOf(1, (width * scale).roundToInt()),
        maxOf(1, (height * scale).roundToInt()),
    )
}
