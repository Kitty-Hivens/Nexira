package dev.hivens.test

import kotlin.test.Test
import kotlin.test.assertEquals

class TestClockTest {

    @Test
    fun `advances and sets deterministically`() {
        val c = TestClock(start = 1_000)
        assertEquals(1_000, c.nowMillis())
        c.advance(500)
        assertEquals(1_500, c.nowMillis())
        c.advance(0)
        assertEquals(1_500, c.nowMillis())
        c.set(0)
        assertEquals(0, c.nowMillis())
    }
}
