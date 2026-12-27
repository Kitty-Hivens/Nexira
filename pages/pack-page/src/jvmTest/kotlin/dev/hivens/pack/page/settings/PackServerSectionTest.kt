package dev.hivens.pack.page.settings

import dev.hivens.worlds.api.Server
import kotlin.test.Test
import kotlin.test.assertEquals

/** The servers a pack can be told to always go to. */
class PackServerSectionTest {

    private val none = ServerChoice(null, "None")

    @Test
    fun `none stands first, then every server of the list once and as it is called there`() {
        val servers = listOf(Server("Mine", "play.example.org"), Server("Again", "play.example.org"), Server("", ""), Server("10.0.0.1", "10.0.0.1", direct = true))
        assertEquals(listOf(none, ServerChoice("play.example.org", "Mine"), ServerChoice("10.0.0.1", "10.0.0.1")), serverChoices(servers, null, "None"))
        assertEquals(listOf(none), serverChoices(emptyList(), null, "None"))
    }

    @Test
    fun `a server chosen before and gone from the list is still there to be seen and left`() {
        val servers = listOf(Server("Mine", "play.example.org"))
        val gone = ServerChoice("old.example.org", "old.example.org")
        assertEquals(listOf(none, gone, ServerChoice("play.example.org", "Mine")), serverChoices(servers, "old.example.org", "None"))
        assertEquals(listOf(none, gone), serverChoices(emptyList(), "old.example.org", "None"), "nor is it lost while the list is not read")
        assertEquals(2, serverChoices(servers, "play.example.org", "None").size)
    }
}
