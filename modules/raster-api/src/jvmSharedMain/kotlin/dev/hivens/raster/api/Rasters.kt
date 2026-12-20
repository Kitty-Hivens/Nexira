package dev.hivens.raster.api

import dev.hivens.module.ApiVersion
import java.util.ServiceLoader

/**
 * The raster API: what a part compiles against to read an encoded picture into pixels and to write pixels as PNG
 * ([Rasters]), and the values it hands over and gets back ([Raster], [RasterSize], [RasterLimits]).
 *
 * A module built against it names [ID] and the version it was built against in its manifest, and the loader
 * refuses it where this launcher carries a version that does not serve that one.
 */
object RasterApi {
    /** What a manifest names this API by. */
    const val ID: String = "nexira.raster.api"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes what is here.
     *
     * A module build stamps its manifest from the `nexira.rasterApi` Gradle property, which a test holds equal to
     * this.
     */
    val VERSION: ApiVersion = ApiVersion(1, 0)
}

/**
 * The raster image codec: reads an encoded picture (PNG, JPEG, GIF, WebP, and whatever else the platform codec
 * reads) into pixels, and writes pixels as PNG.
 *
 * Each platform has its own codec (Skia on the desktop, the Android graphics library on a phone), so no type of
 * either crosses this contract: encoded bytes go in, a [Raster] or PNG bytes come out. A type from one codec here
 * would make every caller compile against that codec, and the provider could no longer be replaced.
 *
 * No method says which thread. Every call is pure work over a byte array: it opens nothing, draws into no window
 * and keeps no state between calls. For anything larger than an icon, the caller does not run it on the thread
 * that draws the interface.
 *
 * Nothing here throws on bad input. A picture comes from a mod archive or a download, so bytes that do not decode
 * are the ordinary case. The answer is null, and the provider logs what went wrong.
 */
interface Rasters {

    /**
     * The size [encoded] declares in its header, read without decoding the pixels, or null where the bytes are
     * not a picture this codec reads.
     */
    fun measure(encoded: ByteArray): RasterSize?

    /**
     * [encoded] decoded into pixels, scaled down to fit a square of [maxEdge] pixels with the ratio kept (zero or
     * less means the picture's own size), or null where the bytes do not decode or the picture is over [limits].
     *
     * The size is read from the header and checked against [limits] BEFORE the pixels are decoded, so a hostile
     * header costs nothing. A picture is only ever scaled down, never up. Where it is animated, the first frame is
     * decoded.
     */
    fun decode(encoded: ByteArray, maxEdge: Int = 0, limits: RasterLimits = RasterLimits.Default): Raster?

    /** [raster] encoded as PNG, or null where the codec cannot write PNG. */
    fun encodePng(raster: Raster): ByteArray?

    companion object {

        /**
         * The codec in this build, found on the class path, or null where the assembly brought none.
         *
         * The contract finds its own implementation, so a caller names this and no codec. The assembly decides
         * which codec answers by what it puts on the class path. A provider registers itself as a service of this
         * interface in `META-INF/services` and is created the first time anything asks.
         *
         * Null rather than a throw: an assembly with no codec decodes no pictures, and every caller has to handle
         * that already.
         */
        val found: Rasters? by lazy {
            ServiceLoader.load(Rasters::class.java, Rasters::class.java.classLoader).firstOrNull()
        }
    }
}
