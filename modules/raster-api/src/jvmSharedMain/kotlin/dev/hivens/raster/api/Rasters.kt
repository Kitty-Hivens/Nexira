package dev.hivens.raster.api

import dev.hivens.module.ApiVersion
import java.util.ServiceLoader

/** The raster API: [Rasters] reads encoded pictures into a [Raster] and writes PNG. */
object RasterApi {
    const val ID: String = "nexira.raster.api"

    /**
     * A minor step only adds, a major step removes or changes. Equal to the `nexira.rasterApi` Gradle property.
     *
     * 1.1: [Rasters.isAnimated], [Rasters.scaled], [turned] and [isFlat].
     */
    val VERSION: ApiVersion = ApiVersion(1, 1)
}

/**
 * The raster codec: reads PNG, JPEG, GIF, WebP and other formats the platform codec reads, and writes PNG. Bytes in,
 * a [Raster] or bytes out, no codec type crosses. No thread is assumed: keep anything larger than an icon off the
 * drawing thread. Bad input returns null, never throws.
 */
interface Rasters {

    /**
     * The size from the header, without decoding pixels, or null for bytes this codec does not read. As the picture is shown:
     * a photo turned by its tags has its sides as [decode] gives them.
     */
    fun measure(encoded: ByteArray): RasterSize?

    /**
     * The pixels, scaled down to fit a [maxEdge] square with the ratio kept (0 or less: own size), or null for bytes that
     * do not decode or a picture over [limits]. Limits are checked on the header before decoding. Never scales up. An
     * animated picture gives its first frame.
     */
    fun decode(encoded: ByteArray, maxEdge: Int = 0, limits: RasterLimits = RasterLimits.Default): Raster?

    /** Whether it holds more than one frame. False for bytes this codec does not read, and from a codec that cannot tell. */
    fun isAnimated(encoded: ByteArray): Boolean = false

    /** [raster] at [size], larger or smaller, or null from a codec that does not scale. */
    fun scaled(raster: Raster, size: RasterSize): Raster? = null

    /** [raster] encoded as PNG, or null where the codec cannot write PNG. */
    fun encodePng(raster: Raster): ByteArray?

    companion object {

        /** The provider on the class path, or null where the assembly brings none. Callers handle null. */
        val found: Rasters? by lazy {
            ServiceLoader.load(Rasters::class.java, Rasters::class.java.classLoader).firstOrNull()
        }
    }
}
