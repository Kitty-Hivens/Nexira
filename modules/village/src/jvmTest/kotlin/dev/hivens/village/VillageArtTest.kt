package dev.hivens.village

import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

/** The village as painted: laid out the same at every hour, however the light moves. */
class VillageArtTest {

    private val width = 440
    private val height = 228

    private fun paint(hour: Int) = VillageArt(width, height, Light.at(LocalDateTime.of(2026, 12, 2, hour, 0))).paint()

    /** Where a layer is painted solid, whatever its colour: the glows and mists laid thinly over the sky left out. */
    private fun shape(pixels: IntArray): List<Boolean> = pixels.map { (it ushr 24) == 0xFF }

    @Test
    fun `the clouds and the woods stand where they stood whatever the hour`() {
        val morning = paint(8)
        val noon = paint(13)
        val evening = paint(19)
        val night = paint(23)
        for (other in listOf(noon, evening, night)) {
            assertEquals(shape(morning.clouds), shape(other.clouds), "the clouds move with the light")
            assertEquals(shape(morning.mid), shape(other.mid), "the woods move with the light")
            assertEquals(morning.campfire, other.campfire)
        }
    }
}
