package dev.hivens.village

import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The New Year's fireworks: when they go up, and that a rocket climbs, bursts and lights the scene. */
class FireworksTest {

    @Test
    fun `they start in the last seconds of the year, are at their fullest after midnight, and die away`() {
        assertEquals(0f, Fireworks.intensity(LocalDateTime.of(2026, 12, 31, 23, 58)))
        assertTrue(Fireworks.intensity(LocalDateTime.of(2026, 12, 31, 23, 59, 55)) in 0.01f..0.5f)
        assertEquals(1f, Fireworks.intensity(LocalDateTime.of(2027, 1, 1, 0, 2)))
        assertTrue(Fireworks.intensity(LocalDateTime.of(2027, 1, 1, 0, 15)) in 0.1f..0.9f)
        assertEquals(0f, Fireworks.intensity(LocalDateTime.of(2027, 1, 1, 0, 30)))
        assertEquals(0f, Fireworks.intensity(LocalDateTime.of(2027, 7, 1, 0, 2)))
    }

    @Test
    fun `a rocket climbs, bursts into sparks and lights the scene`() {
        val fireworks = Fireworks(400, IntArray(400) { 170 })
        var burst = false
        repeat(10 * 60) {
            fireworks.step(1f / 60f, 1f)
            if (fireworks.flash > 0.9f) burst = true
        }
        assertTrue(burst, "a rocket burst within ten seconds")
        assertTrue(fireworks.sparks.isNotEmpty(), "and left sparks in the air")
        assertTrue(fireworks.sparks.all { it.y < 228f }, "sparks stay in the sky while they last")
    }
}
