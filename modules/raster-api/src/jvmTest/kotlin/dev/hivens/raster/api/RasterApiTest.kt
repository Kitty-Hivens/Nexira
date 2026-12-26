package dev.hivens.raster.api

import dev.hivens.module.ApiVersion
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

@Tag("integration")
class RasterApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.rasterApi")) { "the build did not pass nexira.rasterApi" }
        assertEquals(RasterApi.VERSION, ApiVersion.parse(stamped))
    }

    /** A codec's own type here would make every caller compile against that codec. */
    @Test
    fun `nothing in the contract names a codec's own library`() {
        val foreign = listOf("org.jetbrains.skia", "android.graphics", "java.awt", "javax.imageio", "androidx.compose")
        val members = listOf(Rasters::class.java, Raster::class.java, RasterSize::class.java, RasterLimits::class.java)
            .flatMap { type -> type.declaredMethods.map { it.toGenericString() } + type.declaredFields.map { it.toGenericString() } }
        val wrong = members.filter { signature -> foreign.any { signature.contains(it, ignoreCase = true) } }
        assertTrue(wrong.isEmpty(), "the raster contract names $wrong")
    }

    @Test
    fun `a raster is exactly width times height times four bytes`() {
        Raster(2, 3, ByteArray(24))
        assertFailsWith<IllegalArgumentException> { Raster(2, 3, ByteArray(23)) }
        assertFailsWith<IllegalArgumentException> { Raster(0, 3, ByteArray(0)) }
    }

    @Test
    fun `straight RGBA becomes ARGB with alpha in the top byte`() {
        val raster = Raster(2, 1, byteArrayOf(0x10, 0x20, 0x30, 0xFF.toByte(), 0x01, 0x02, 0x03, 0x80.toByte()))
        assertContentEquals(intArrayOf(0xFF102030.toInt(), 0x80010203.toInt()), raster.toArgb())
    }

    @Test
    fun `fitting keeps the ratio, never scales up, and keeps every side at least one pixel`() {
        assertEquals(RasterSize(128, 64), RasterSize(512, 256).fitInto(128))
        assertEquals(RasterSize(64, 64), RasterSize(64, 64).fitInto(128))
        assertEquals(RasterSize(128, 1), RasterSize(4000, 2).fitInto(128))
        assertEquals(RasterSize(512, 256), RasterSize(512, 256).fitInto(0))
    }

    @Test
    fun `a side that lands on a half pixel rounds up`() {
        assertEquals(RasterSize(128, 3), RasterSize(256, 5).fitInto(128))
    }

    @Test
    fun `the alpha of a pixel is read from its fourth byte`() {
        val raster = Raster(2, 2, ByteArray(16).also { it[15] = 0x80.toByte(); it[3] = 0xFF.toByte() })
        assertEquals(listOf(255, 0, 0, 128), listOf(raster.alphaAt(0, 0), raster.alphaAt(1, 0), raster.alphaAt(0, 1), raster.alphaAt(1, 1)))
    }

    @Test
    fun `a frame of about one colour is flat, and one with something on it is not`() {
        fun raster(value: (Int) -> Int) = Raster(64, 64, ByteArray(64 * 64 * 4) { value(it / 4).toByte() })
        assertTrue(raster { 0 }.isFlat())
        assertTrue(raster { it % 8 }.isFlat(), "the noise of a codec")
        assertFalse(raster { if (it > 2048) 200 else 0 }.isFlat())
    }

    @Test
    fun `a hostile header's pixel count does not overflow`() {
        assertEquals(100_000L * 100_000L, RasterSize(100_000, 100_000).pixels)
    }

    @Test
    fun `the default limits are 4096 by 4096 pixels and 32 MiB`() {
        assertEquals(RasterSize(4096, 4096).pixels, RasterLimits.Default.maxPixels)
        assertEquals(32L * 1024 * 1024, RasterLimits.Default.maxSourceBytes)
    }
}
