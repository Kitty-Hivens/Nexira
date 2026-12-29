package dev.hivens.platform.sdl

import kotlin.test.Test
import kotlin.test.assertEquals

/** When a frame is due, which is what makes a movement even. */
class BeatTest {

    @Test
    fun `what moves is drawn as often as the screen shows, though the loop comes a little late to every frame`() {
        for (hz in listOf(60, 144, 200)) {
            val frame = SECOND / hz
            var now = 0L
            var drawnAt = 0L
            var frames = 0
            while (now < 10 * SECOND) {
                val due = drawnAt + frame
                if (now >= due) {
                    drawnAt = beatOf(due, now, frame)
                    frames++
                }
                // The queue is waited on in whole milliseconds, one at the least.
                now += ((drawnAt + frame - now) / MILLI).coerceAtLeast(1) * MILLI
            }
            assertEquals(10.0 * hz, frames.toDouble(), 2.0, "frames in ten seconds at $hz")
        }
    }

    @Test
    fun `a frame after a rest is not followed by those the rest left out`() {
        assertEquals(500 * MILLI, beatOf(due = 20 * MILLI, now = 500 * MILLI, frame = 16 * MILLI))
    }

    private companion object {
        const val SECOND = 1_000_000_000L
        const val MILLI = 1_000_000L
    }
}
