package dev.hivens.backgrounds.skinema

import dev.hivens.raster.api.Raster
import dev.hivens.raster.api.RasterSize
import dev.hivens.raster.api.Rasters
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.junit.jupiter.api.Tag

/** The cover made of a frame. */
@Tag("integration")
class ClipPictureTest {
    private fun frame(width: Int, height: Int, colour: (Int, Int) -> Int) = Raster(
        width, height,
        ByteArray(width * height * 4) { i -> if (i % 4 == 3) -1 else if (i % 4 == 0) colour(i / 4 % width, i / 4 / width).toByte() else 0 },
    )

    private fun decoded(frame: Raster, turn: Int): Raster {
        val picture = assertNotNull(pictureOf(frame, turn))
        return assertNotNull(assertNotNull(Rasters.found).decode(picture.bytes))
    }

    private fun Raster.red(x: Int, y: Int) = pixels[(y * width + x) * 4].toInt() and 0xFF

    @Test
    fun `a black frame is no cover, nor one with a trace of noise`() {
        assertNull(pictureOf(frame(64, 64) { _, _ -> 0 }, 0))
        assertNull(pictureOf(frame(64, 64) { x, _ -> x % 8 }, 0))
    }

    @Test
    fun `a frame is made no larger than a cover is shown`() =
        assertEquals(RasterSize(512, 288), decoded(frame(1920, 1080) { x, _ -> x * 255 / 1920 }, 0).size)

    @Test
    fun `a frame stored on its side is turned as it is seen`() {
        // Bright at the left as it is stored.
        val stored = frame(40, 20) { x, _ -> if (x < 20) 255 else 0 }
        val quarter = decoded(stored, 90)
        assertEquals(RasterSize(20, 40), quarter.size)
        assertEquals(255 to 0, quarter.red(10, 2) to quarter.red(10, 37))
        val half = decoded(stored, 180)
        assertEquals(0 to 255, half.red(2, 10) to half.red(37, 10))
        val back = decoded(stored, 270)
        assertEquals(0 to 255, back.red(10, 2) to back.red(10, 37))
    }
}
