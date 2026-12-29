package dev.hivens.raster.image

import androidx.compose.ui.graphics.toPixelMap
import dev.hivens.raster.api.Raster
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.jupiter.api.Tag

@Tag("integration")
class RasterImageTest {
    @Test
    fun `the image has the raster's pixels, each colour where it was`() {
        val raster = Raster(2, 1, byteArrayOf(-1, 0, 0, -1, 0, 0, -1, -1))
        val pixels = raster.toImageBitmap().toPixelMap()
        assertEquals(1f, pixels[0, 0].red)
        assertEquals(0f, pixels[0, 0].blue)
        assertEquals(1f, pixels[1, 0].blue)
        assertEquals(0f, pixels[1, 0].red)
    }
}
