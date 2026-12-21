package dev.hivens.vector.api

/**
 * The requested size, in pixels, and the limits. Zero means the size the document declares. With only one side set,
 * the other follows the document's ratio.
 */
data class VectorAsk @JvmOverloads constructor(
    val width: Int = 0,
    val height: Int = 0,
    val limits: VectorLimits = VectorLimits.Default,
)

/**
 * Limits for an untrusted document. Only what the renderer does not guard itself: resvg 0.51.0 refuses `use` expansion
 * bombs and reference loops, but not a huge declared size (100000 pixels a side took 27 s, the same document capped
 * at [maxEdge] under 0.2 s).
 *
 * - [maxEdge]: the longest drawn edge, in pixels. A larger document is drawn smaller, ratio kept, not refused.
 * - [maxSourceBytes]: the largest document. The reader checks it before parsing too.
 *
 * One constructor overload per default, so a module compiled against these two limits keeps working when a third is
 * added.
 */
data class VectorLimits @JvmOverloads constructor(
    val maxEdge: Int = 4096,
    val maxSourceBytes: Long = 8L * 1024 * 1024,
) {
    companion object {
        /** The limits every caller uses so far. */
        val Default: VectorLimits = VectorLimits()
    }
}

/**
 * A rasterised document: [width] by [height] pixels, RGBA8888, PREMULTIPLIED alpha, rows without padding
 * (`width * 4` bytes per row). Handing it to code that expects straight alpha gives grey halos on antialiased edges.
 */
class VectorRaster(
    val width: Int,
    val height: Int,
    val pixels: ByteArray,
) {
    init {
        require(width > 0 && height > 0) { "a raster of ${width}x$height is nothing to draw" }
        require(pixels.size == width * height * 4) {
            "a ${width}x$height raster is ${width * height * 4} bytes of RGBA, not ${pixels.size}"
        }
    }
}
