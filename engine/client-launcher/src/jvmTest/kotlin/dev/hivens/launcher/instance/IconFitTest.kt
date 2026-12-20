package dev.hivens.launcher.instance

import dev.hivens.raster.api.Raster
import dev.hivens.raster.api.RasterLimits
import dev.hivens.raster.api.RasterSize
import dev.hivens.raster.api.Rasters
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import org.junit.jupiter.api.Tag

/** The icon bound against the desktop codec the assembly carries. */
@Tag("integration")
class IconFitTest {

    private val codec = assertNotNull(Rasters.found, "the test runtime carries the desktop raster codec")
    private val fit = IconFit(codec)

    private fun png(width: Int, height: Int): ByteArray {
        val pixels = ByteArray(width * height * 4) { i -> if (i % 4 == 3) -1 else (i % 4 * 60).toByte() }
        return assertNotNull(codec.encodePng(Raster(width, height, pixels)))
    }

    private fun sizeOf(bytes: ByteArray): RasterSize = assertNotNull(codec.measure(bytes))

    @Test
    fun `an oversized icon is fitted into 128 pixels with its ratio kept`() {
        assertEquals(RasterSize(128, 64), sizeOf(assertNotNull(fit.fit(png(512, 256)))))
    }

    @Test
    fun `a small icon is kept byte for byte`() {
        val original = png(64, 64)
        assertSame(original, fit.fit(original))
    }

    @Test
    fun `an unreadable icon is kept only when it is small`() {
        val smallJunk = ByteArray(10 * 1024) { it.toByte() }
        assertContentEquals(smallJunk, fit.fit(smallJunk))
        assertNull(fit.fit(ByteArray(200 * 1024) { it.toByte() }))
    }

    /**
     * A picture over the pixel limit stands in for a decompression bomb: the header check refuses it before the
     * pixels are decoded, and with nothing kept undecoded the icon is dropped.
     */
    @Test
    fun `a picture over the pixel limit is refused before it is decoded`() {
        val strict = IconFit(codec, keepUndecodedUpTo = 0, limits = RasterLimits(maxPixels = 500_000L))
        assertNull(strict.fit(png(1000, 1000)))
    }

    @Test
    fun `a picture under the pixel limit is still fitted`() {
        assertEquals(RasterSize(128, 128), sizeOf(assertNotNull(fit.fit(png(2000, 2000)))))
    }

    @Test
    fun `with no codec in the assembly the icon is kept as it is`() {
        val bytes = ByteArray(200 * 1024)
        assertSame(bytes, IconFit(rasters = null).fit(bytes))
    }
}
