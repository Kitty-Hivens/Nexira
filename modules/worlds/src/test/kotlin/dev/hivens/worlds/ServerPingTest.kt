package dev.hivens.worlds

import dev.hivens.worlds.api.ServerStatus
import java.io.DataInputStream
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The question put to a server on this machine, and what is made of its answers. */
class ServerPingTest {

    private fun number(value: Int): ByteArray {
        var left = value
        val bytes = ArrayList<Byte>()
        do {
            val rest = left ushr 7
            bytes += ((left and 0x7F) or (if (rest != 0) 0x80 else 0)).toByte()
            left = rest
        } while (left != 0)
        return bytes.toByteArray()
    }

    private fun answer(text: String): ByteArray {
        val body = text.encodeToByteArray().let { byteArrayOf(0) + number(it.size) + it }
        return number(body.size) + body
    }

    /** A server that takes one question, keeps the host and the port it was greeted with, and sends [reply]. */
    private fun <T> serving(reply: ByteArray, greeted: AtomicReference<Pair<String, Int>> = AtomicReference(), ask: (Int) -> T): T =
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
            val answering = thread {
                val _ = runCatching {
                    server.accept().use { client ->
                        val input = DataInputStream(client.getInputStream())
                        input.readByte()
                        input.readByte()
                        repeat(5) { input.readByte() } // the version of no client
                        val host = ByteArray(input.readByte().toInt()).also(input::readFully).decodeToString()
                        greeted.set(host to input.readUnsignedShort())
                        repeat(3) { input.readByte() }
                        client.getOutputStream().write(reply)
                        client.getOutputStream().flush()
                        // Held open: a server that never finishes is cut off by the asker.
                        input.read()
                    }
                }
            }
            ask(server.localPort).also { server.close(); answering.join(2_000) }
        }

    private val ping = ServerPing(patience = 1_500, record = { null })

    @Test
    fun `it is asked as it was typed and answers how many play and who`() {
        val greeted = AtomicReference<Pair<String, Int>>()
        val text = """{"players":{"max":20,"online":3,"sample":[{"name":"Steve","id":"8667ba71-b85a-4004-af54-457a9734eed7"},{"name":"Alex","id":"ec561538-f3fd-461d-aff5-086b22154bce"}]},"description":"hi"}"""
        serving(answer(text), greeted) { port ->
            val status = ping.ask("localhost:$port")
            assertEquals(ServerStatus.Online(3, 20, listOf("Steve", "Alex"), status.latencyMillis), status)
            assertEquals("localhost" to port, greeted.get())
        }
    }

    @Test
    fun `a host with a record is asked where the record says, under its own name`() {
        val greeted = AtomicReference<Pair<String, Int>>()
        serving(answer("""{"players":{"max":1,"online":0}}"""), greeted) { port ->
            ServerPing(1_500) { ServerAddress("localhost", port) }.ask("play.example.org")
            assertEquals("play.example.org" to 25565, greeted.get())
        }
    }

    @Test
    fun `the lines a server puts among its players are no players`() {
        val text = """{"players":{"max":9,"online":5,"sample":[{"name":"§aJoin us","id":"8667ba71-b85a-4004-af54-457a9734eed7"},{"name":"Discord","id":"00000000-0000-0000-0000-000000000000"},{"name":"Steve","id":"8667ba71-b85a-4004-af54-457a9734eed7"},{}]}}"""
        assertEquals(listOf("Steve"), ServerPing.read(text, 1).named)
    }

    @Test
    fun `what is no answer is a failure and no crash`() {
        for (text in listOf("nonsense", "[]")) {
            assertFailsWith<IOException>(text) { ServerPing.read(text, 1) }
        }
        val huge = number(ServerPing.LARGEST + 1)
        serving(huge) { port -> assertFailsWith<IOException> { ping.ask("localhost:$port") } }
    }

    @Test
    fun `a server that does not say how many play is there all the same`() {
        for (text in listOf("{}", """{"players":{}}""", """{"players":{"online":"many"}}""")) assertNull(ServerPing.read(text, 1).players, text)
    }

    @Test
    fun `only a name without a port of its own is looked up for a record`() {
        val looked = ArrayList<String>()
        val ping = ServerPing(200) { looked += it; ServerAddress("127.0.0.1", 1) }
        for (typed in listOf("one.example.org", "two.example.org:25565")) assertFailsWith<IOException> { ping.ask(typed) }
        for (typed in listOf("127.0.0.1:1", "[::1]:1")) assertFailsWith<IOException> { ping.ask(typed) }
        assertEquals(listOf("one.example.org", "two.example.org"), looked)
        assertEquals(listOf(false, false, true), listOf("10.0.0.7", "[::1]", "a1.example.org").map { ServerAddress.of(it)?.isNamed })
    }

    @Test
    fun `a server that says half and goes quiet is left after the deadline`() {
        val before = System.nanoTime()
        serving(number(500) + number(0) + number(400) + "{".encodeToByteArray()) { port -> assertFailsWith<IOException> { ping.ask("localhost:$port") } }
        assertTrue((System.nanoTime() - before) / 1_000_000 < 5_000)
    }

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

    /** A phone cannot ask for the record, and a server that plays behind one was called silent there. */
    @Test
    fun `where records cannot be asked for, a name that does not answer says nothing of the server`() {
        val phone = ServerPing(200, recordsAsked = { false }) { null }
        assertFailsWith<ServerPing.ElsewherePerhaps> { phone.ask("nowhere.invalid") }
        for (typed in listOf("127.0.0.1:1", "localhost:1")) assertFalse(assertFailsWith<IOException> { phone.ask(typed) } is ServerPing.ElsewherePerhaps, typed)
    }
}
