package dev.hivens.playback.api

import dev.hivens.module.ApiVersion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlaybackApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.playbackApi")) { "the build did not pass nexira.playbackApi" }
        assertEquals(PlaybackApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `a build with no provider has no engine`() {
        assertNull(PlaybackEngine.found)
    }

    @Test
    fun `a running playhead moves with the clock, at its rate`() {
        val start = Playhead(positionMs = 1_000, atNanos = 5_000_000_000, running = true)
        assertEquals(1_000, start.at(5_000_000_000))
        assertEquals(3_500, start.at(7_500_000_000))
        assertEquals(6_000, start.copy(rate = 2f).at(7_500_000_000))
    }

    @Test
    fun `a stopped playhead stands, and a clock read before it does not take it back`() {
        val start = Playhead(positionMs = 1_000, atNanos = 5_000_000_000, running = false)
        assertEquals(1_000, start.at(9_000_000_000))
        assertEquals(1_000, start.copy(running = true).at(4_000_000_000))
    }

    /** The clock's zero is anywhere, a negative number included. */
    @Test
    fun `the clock may be negative`() {
        assertEquals(1_000, Playhead(positionMs = 0, atNanos = -3_000_000_000, running = true).at(-2_000_000_000))
    }
}
