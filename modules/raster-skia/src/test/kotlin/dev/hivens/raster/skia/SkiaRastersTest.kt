package dev.hivens.raster.skia

import dev.hivens.raster.api.Raster
import dev.hivens.raster.api.RasterLimits
import dev.hivens.raster.api.RasterSize
import dev.hivens.raster.api.Rasters
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

@Tag("integration")
class SkiaRastersTest {

    private val codec = SkiaRasters()

    /** A [width] by [height] PNG of one colour, written by the codec itself. */
    private fun png(width: Int, height: Int, r: Int = 30, g: Int = 144, b: Int = 255, a: Int = 255): ByteArray {
        val pixels = ByteArray(width * height * 4)
        for (i in 0 until width * height) {
            pixels[i * 4] = r.toByte(); pixels[i * 4 + 1] = g.toByte(); pixels[i * 4 + 2] = b.toByte(); pixels[i * 4 + 3] = a.toByte()
        }
        return assertNotNull(codec.encodePng(Raster(width, height, pixels)))
    }

    @Test
    fun `the contract finds this codec on the class path`() {
        assertIs<SkiaRasters>(Rasters.found)
    }

    @Test
    fun `a PNG's size is read from its header`() {
        assertEquals(RasterSize(512, 256), codec.measure(png(512, 256)))
    }

    @Test
    fun `a picture is decoded at its own size where no bound is asked`() {
        val raster = assertNotNull(codec.decode(png(40, 20)))
        assertEquals(RasterSize(40, 20), raster.size)
        assertEquals(30, raster.pixels[0].toInt() and 0xFF)
        assertEquals(255, raster.pixels[3].toInt() and 0xFF)
    }

    @Test
    fun `a picture is scaled down to the bound with its ratio kept, and never up`() {
        assertEquals(RasterSize(128, 64), assertNotNull(codec.decode(png(512, 256), maxEdge = 128)).size)
        assertEquals(RasterSize(64, 64), assertNotNull(codec.decode(png(64, 64), maxEdge = 128)).size)
    }

    /**
     * Straight alpha in, straight alpha out. A codec that handed back premultiplied pixels would return the colour
     * darkened by the alpha, about half of each channel here.
     */
    @Test
    fun `a half transparent colour comes back as it went in`() {
        val raster = assertNotNull(codec.decode(png(8, 8, r = 200, g = 100, b = 50, a = 128)))
        val back = raster.pixels.take(4).map { it.toInt() and 0xFF }
        listOf(200, 100, 50, 128).zip(back).forEach { (want, got) -> assertTrue(abs(want - got) <= 2, "wanted $want, got $got in $back") }
    }

    @Test
    fun `scaling keeps straight alpha too`() {
        val raster = assertNotNull(codec.decode(png(256, 256, r = 200, g = 100, b = 50, a = 128), maxEdge = 32))
        val back = raster.pixels.take(4).map { it.toInt() and 0xFF }
        listOf(200, 100, 50, 128).zip(back).forEach { (want, got) -> assertTrue(abs(want - got) <= 3, "wanted $want, got $got in $back") }
    }

    @Test
    fun `a picture over the pixel limit is refused before it is decoded`() {
        assertNull(codec.decode(png(1000, 1000), limits = RasterLimits(maxPixels = 500_000L)))
    }

    @Test
    fun `bytes over the source limit are refused`() {
        assertNull(codec.decode(png(16, 16), limits = RasterLimits(maxSourceBytes = 8L)))
    }

    @Test
    fun `bytes that are not a picture decode to nothing and measure to nothing`() {
        val junk = ByteArray(4096) { it.toByte() }
        assertNull(codec.measure(junk))
        assertNull(codec.decode(junk))
    }
}
