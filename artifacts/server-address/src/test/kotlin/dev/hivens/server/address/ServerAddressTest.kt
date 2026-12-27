package dev.hivens.server.address

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ServerAddressTest {

    @Test
    fun `an address is read as the game reads it`() {
        assertEquals(ServerAddress("play.example.org", null), ServerAddress.of(" play.example.org "))
        assertEquals(ServerAddress("play.example.org", 25570), ServerAddress.of("play.example.org:25570"))
        assertEquals(ServerAddress("::1", 25570), ServerAddress.of("[::1]:25570"))
        assertEquals(ServerAddress("fe80::1", null), ServerAddress.of("fe80::1"))
        assertEquals(ServerAddress("xn--e1afmkfd.xn--p1ai", null), ServerAddress.of("пример.рф"))
        for (wrong in listOf("", "host:", "host:port", "host:70000", "[::1", "[]:1")) assertNull(ServerAddress.of(wrong), wrong)
    }

    @Test
    fun `a record is read by its port and host`() {
        assertEquals(ServerAddress("node.example.org", 25571), ServerRecord.parse("0 5 25571 node.example.org."))
        assertNull(ServerRecord.parse("0 5 0 node.example.org."))
        assertNull(ServerRecord.parse("nonsense"))
    }

    @Test
    fun `only a name without a port of its own is looked up, and one with no record stands where it says`() {
        val looked = ArrayList<String>()
        fun follow(typed: String) = ServerRecord.follow(ServerAddress.of(typed)!!) { looked += it; ServerAddress("node.example.org", 25571).takeIf { looked.size == 1 } }

        assertEquals(ServerAddress("node.example.org", 25571), follow("play.example.org:25565"))
        assertEquals(ServerAddress("play.example.net", null), follow("play.example.net"))
        for (typed in listOf("play.example.org:25570", "10.0.0.7", "[::1]")) assertEquals(ServerAddress.of(typed), follow(typed))
        assertEquals(listOf("play.example.org", "play.example.net"), looked)
    }
}
