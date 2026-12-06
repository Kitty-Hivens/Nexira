package dev.hivens.clock

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ClockTest {

    @Test
    fun `system clock tracks wall time`() {
        val before = System.currentTimeMillis()
        val t = SystemClock.nowMillis()
        assertTrue(t >= before, "system clock must be monotonic with wall time")
    }

    @Test
    fun `a clock is whatever answers the question`() {
        val stopped = Clock { 7 }
        assertEquals(7, stopped.nowMillis())
    }
}
