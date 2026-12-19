package dev.hivens.launch

import kotlin.test.Test
import kotlin.test.assertEquals

class PlayClockTest {
    private val second = 1_000_000_000L
    private val tick = 30 * second

    @Test
    fun `a session read tick by tick counts every second of it`() {
        val clock = PlayClock(0, tick)
        val total = (1..10).sumOf { clock.take(it * tick) }
        assertEquals(300, total)
    }

    @Test
    fun `the part of a second left over is counted in the next take`() {
        val clock = PlayClock(0, tick)
        assertEquals(1, clock.take(1_600_000_000))
        assertEquals(2, clock.take(3_200_000_000))
    }

    @Test
    fun `a night the machine slept through is not played`() {
        val clock = PlayClock(0, tick)
        assertEquals(30, clock.take(tick))
        assertEquals(0, clock.take(tick + 8 * 3600 * second), "the night")
        assertEquals(30, clock.take(2 * tick + 8 * 3600 * second), "playing again after it")
    }

    @Test
    fun `a tick that came a little late still counts`() {
        val clock = PlayClock(0, tick)
        assertEquals(75, clock.take(75 * second))
    }

    @Test
    fun `a clock read twice at once or backwards adds nothing`() {
        val clock = PlayClock(10 * second, tick)
        assertEquals(0, clock.take(10 * second))
        assertEquals(0, clock.take(5 * second))
    }
}
