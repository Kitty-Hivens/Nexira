package dev.hivens.village

import java.time.Instant
import java.time.LocalDateTime
import java.time.MonthDay
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LightTest {

    private fun at(hour: Int, minute: Int = 0) = Light.at(LocalDateTime.of(2026, 7, 1, hour, minute))

    @Test
    fun `the sun is up by day, highest at one, and the moon has the night`() {
        val noon = at(13)
        assertFalse(noon.moon)
        assertEquals(1f, noon.phase)
        assertTrue(noon.bodyY < at(8).bodyY, "the sun climbs towards the middle of the day")
        assertTrue(at(23).moon)
        assertTrue(at(1).phase < -0.9f, "deep night after midnight")
    }

    @Test
    fun `the sun crosses the frame left to right`() {
        assertTrue(at(7).bodyX < at(13).bodyX && at(13).bodyX < at(19).bodyX)
    }

    @Test
    fun `dusk glows and noon does not`() {
        assertTrue(at(19, 45).glow > 0.7f)
        assertEquals(0f, at(13).glow)
    }

    @Test
    fun `winter runs from December to February`() {
        assertTrue(Light.isWinter(MonthDay.of(12, 1)))
        assertTrue(Light.isWinter(MonthDay.of(2, 28)))
        assertFalse(Light.isWinter(MonthDay.of(3, 1)))
        assertFalse(Light.isWinter(MonthDay.of(11, 30)))
    }

    @Test
    fun `the moon's age follows its month`() {
        // A new moon on 13 January 2024, 11:57 UTC, and a full moon on 25 January 2024, 17:54 UTC.
        val newMoon = Light.moonPhase(Instant.parse("2024-01-11T11:57:00Z"))
        val full = Light.moonPhase(Instant.parse("2024-01-25T17:54:00Z"))
        assertTrue(newMoon < 0.03f || newMoon > 0.97f, "new moon at $newMoon")
        assertTrue(full in 0.46f..0.54f, "full moon at $full")
    }

    @Test
    fun `a sun or a moon put down at a column stands over that column`() {
        val width = 440
        for (moon in listOf(false, true)) for (column in listOf(60f, 220f, 380f)) {
            val now = LocalDateTime.of(2026, 12, 2, if (moon) 2 else 12, 0)
            val light = Light.at(momentAt(column, width, moon, now))
            assertEquals(moon, light.moon, "still the ${if (moon) "moon" else "sun"} at $column")
            assertTrue(abs(light.bodyX * width - column) < 1.5f, "put down at $column, stands at ${light.bodyX * width}")
        }
    }
}
