package dev.hivens.player.api

import dev.hivens.module.ApiVersion
import kotlin.test.Test
import kotlin.test.assertEquals

class PlayerApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.playerApi")) { "the build did not pass nexira.playerApi" }
        assertEquals(PlayerApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `the latest to take is ahead, one that stands by is behind it, and one that dropped asks for nothing`() {
        val first = ChannelClaim()
        val second = ChannelClaim()
        val waiting = ChannelClaim().also { it.standBy() }
        first.take()
        second.take()
        assertEquals(listOf(waiting, first, second), listOf(second, waiting, first).sortedBy { it.order.value })
        first.take()
        assertEquals(first, listOf(first, second).maxBy { it.order.value })
        second.drop()
        assertEquals(ChannelClaim.NONE, second.order.value)
    }
}
