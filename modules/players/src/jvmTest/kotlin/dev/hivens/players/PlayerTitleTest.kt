package dev.hivens.players

import kotlin.test.Test
import kotlin.test.assertEquals

/** The line a player writes the track in. How a file with no tags is named is the player API's. */
class PlayerTitleTest {
    private val s = playersStrings("en")

    @Test
    fun `a loaded track is named`() = assertEquals("Bus Stop", playerTitle(ShownTrack(title = "Bus Stop"), s))

    @Test
    fun `nothing loaded asks for a file`() = assertEquals(s.text("audioPickTrack"), playerTitle(track = null, s))
}
