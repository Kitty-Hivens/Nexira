package dev.hivens.accounts.nx

import dev.hivens.raster.api.Raster
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** What of a skin is the player's face. */
class PlayerHeadTest {

    private val face = 0xFF102030.toInt()
    private val hat = 0xFFAA0000.toInt()

    /** A skin [cell] pixels to one of the ordinary size, clear but for what [colour] says of each ordinary pixel. */
    private fun skin(width: Int, height: Int, cell: Int = 1, colour: (x: Int, y: Int) -> Int): Raster {
        val bytes = ByteArray(width * cell * height * cell * 4)
        for (y in 0 until height * cell) for (x in 0 until width * cell) {
            val c = colour(x / cell, y / cell)
            val o = (y * width * cell + x) * 4
            bytes[o] = (c shr 16).toByte(); bytes[o + 1] = (c shr 8).toByte(); bytes[o + 2] = c.toByte(); bytes[o + 3] = (c ushr 24).toByte()
        }
        return Raster(width * cell, height * cell, bytes)
    }

    private fun inFace(x: Int, y: Int) = x in 8..15 && y in 8..15
    private fun inHat(x: Int, y: Int) = x in 40..47 && y in 8..15

    @Test
    fun `the hat lies over the face where it has something`() {
        val head = assertNotNull(faceIn(skin(64, 64) { x, y -> if (inFace(x, y)) face else if (inHat(x, y) && y == 8) hat else 0 }))
        assertEquals(List(8) { hat } + List(56) { face }, head.toList())
    }

    @Test
    fun `a larger skin is read by the same cells`() {
        val head = assertNotNull(faceIn(skin(64, 64, cell = 4) { x, y -> if (inFace(x, y)) (if (x == 8) hat else face) else 0 }))
        assertEquals(List(8) { listOf(hat) + List(7) { face } }.flatten(), head.toList())
    }

    @Test
    fun `an old skin with no transparency has no hat`() {
        val head = assertNotNull(faceIn(skin(64, 32) { x, y -> if (inFace(x, y)) face else 0xFF000000.toInt() }))
        assertEquals(List(64) { face }, head.toList())
    }

    @Test
    fun `a picture that is no skin has no face`() {
        assertNull(faceIn(skin(32, 32) { _, _ -> face }))
        assertNull(faceIn(skin(64, 16) { _, _ -> face }))
    }
}
