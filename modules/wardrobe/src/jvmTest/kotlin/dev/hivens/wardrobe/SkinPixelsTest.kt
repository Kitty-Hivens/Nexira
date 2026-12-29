package dev.hivens.wardrobe

import dev.hivens.raster.api.Raster
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertEquals

class SkinPixelsTest {

    /** Every kept skin has one, so the way it is made cannot change. */
    @Test
    fun `a fingerprint is of alpha, red, green and blue in that order, and of nothing under a clear pixel`() {
        val raster = Raster(1, 2, byteArrayOf(1, 2, 3, 0, 4, 5, 6, 7))
        val expected = MessageDigest.getInstance("SHA-256").digest(byteArrayOf(0, 0, 0, 0, 7, 4, 5, 6))

        assertEquals(expected.joinToString("") { "%02x".format(it) }, raster.fingerprint())
    }
}
