package dev.hivens.raster

import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.junit.jupiter.api.Tag

@Tag("integration")
class RasterTest {

    @Test
    fun `the pixels come out in their own colours and places`() {
        val png = Bitmap().use { bitmap ->
            bitmap.allocPixels(ImageInfo(2, 1, ColorType.BGRA_8888, ColorAlphaType.PREMUL))
            bitmap.installPixels(byteArrayOf(0x33, 0x22, 0x11, -1, 0, 0, 0, 0))
            Image.makeFromBitmap(bitmap).encodeToData(EncodedImageFormat.PNG)!!.bytes
        }
        val raster = assertNotNull(decodeRaster(png))
        assertEquals(2 to 1, raster.width to raster.height)
        assertEquals(listOf(0xFF112233.toInt(), 0), raster.argb.toList())
        assertEquals(listOf(255, 0), listOf(raster.alphaAt(0, 0), raster.alphaAt(1, 0)))
    }

    @Test
    fun `bytes that are no picture are none`() = assertNull(decodeRaster(byteArrayOf(1, 2, 3)))
}
