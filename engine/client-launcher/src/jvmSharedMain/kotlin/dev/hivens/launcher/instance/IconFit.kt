package dev.hivens.launcher.instance

import dev.hivens.raster.api.RasterLimits
import dev.hivens.raster.api.Rasters

/**
 * The bound the content scan puts on a mod's icon before it keeps it.
 *
 * A mod can declare a logo of several megabytes while every list draws it at row size, and an unbounded icon makes
 * the scan cache entry too large to store and the content list's memory grow with it. So an icon is fitted into
 * [maxSide] pixels and written back as PNG.
 *
 * - An icon already within [maxSide] and within [keepUndecodedUpTo] bytes is kept as it is, byte for byte, which
 *   also keeps a small animated GIF animated.
 * - An icon the codec cannot read is kept only when it is small enough to be harmless, since the picture loader
 *   may still be able to draw it.
 * - The size is read from the header first, and a picture declaring more than [RasterLimits.maxPixels] is not
 *   decoded, so a hostile archive cannot make the scan allocate hundreds of millions of pixels.
 * - With no codec in the assembly, the icon is kept as it is, and the scan cache's own entry size limit applies.
 */
internal class IconFit(
    private val rasters: Rasters? = Rasters.found,
    private val maxSide: Int = 128,
    private val keepUndecodedUpTo: Int = 64 * 1024,
    private val limits: RasterLimits = RasterLimits.Default,
) {

    /** [bytes] fitted, kept as they are, or null where the icon is dropped. */
    fun fit(bytes: ByteArray): ByteArray? {
        val codec = rasters ?: return bytes
        val size = codec.measure(bytes) ?: return keepIfSmall(bytes)
        if (size.pixels > limits.maxPixels) return keepIfSmall(bytes)
        if (size.width <= maxSide && size.height <= maxSide && bytes.size <= keepUndecodedUpTo) return bytes
        val raster = codec.decode(bytes, maxSide, limits) ?: return keepIfSmall(bytes)
        return codec.encodePng(raster) ?: keepIfSmall(bytes)
    }

    private fun keepIfSmall(bytes: ByteArray): ByteArray? = bytes.takeIf { it.size <= keepUndecodedUpTo }
}
