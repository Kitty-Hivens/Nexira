package dev.hivens.worlds

import dev.hivens.server.address.ServerAddress
import dev.hivens.server.address.ServerRecord
import dev.hivens.worlds.api.ServerStatus
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException

/**
 * Asks a server what the game asks it for its server list: how many play, who and how far it is. No account takes part, and
 * the server learns the address of the machine that asks and the host it was asked as.
 *
 * The server is a stranger, so what it answers is read to a limit of [LARGEST] bytes, and it has [patience] milliseconds
 * from the first attempt to reach it, however slowly it sends. The lookup of its name comes before that and has the
 * system's own patience.
 */
internal class ServerPing(
    private val patience: Int = 6_000,
    private val recordsAsked: () -> Boolean = { ServerRecord.canBeAsked },
    private val record: (String) -> ServerAddress? = ServerRecord::of,
) {

    /**
     * What the server at [typed] answers. Throws where it does not, or answers something else, and [ElsewherePerhaps]
     * where it may stand somewhere this system cannot learn of.
     */
    fun ask(typed: String): ServerStatus.Online {
        val address = ServerAddress.of(typed) ?: throw IOException("$typed is no address")
        return try {
            ask(address)
        } catch (e: IOException) {
            throw if (address.port == null && address.isNamed && !recordsAsked()) ElsewherePerhaps(e) else e
        }
    }

    private fun ask(address: ServerAddress): ServerStatus.Online {
        val real = ServerRecord.follow(address, record)
        val there = InetSocketAddress(real.host, real.port ?: ServerAddress.DEFAULT_PORT)
        Socket().use { socket ->
            socket.tcpNoDelay = true
            val called = System.nanoTime()
            val until = called + patience * 1_000_000L
            socket.connect(there, patience)
            // A connection is one way there and back. The answer itself takes as long as the server needs to write it.
            val delay = (System.nanoTime() - called) / 1_000_000
            val input = Deadline(socket, until)
            val output = socket.getOutputStream()
            output.write(packet { greet(address.host, address.port ?: ServerAddress.DEFAULT_PORT) } + packet { number(ASK) })
            output.flush()
            val size = input.number()
            if (size !in 1..LARGEST) throw IOException("an answer of $size bytes")
            if (input.number() != ASK) throw IOException("not an answer to the question")
            val length = input.number()
            if (length !in 1..size) throw IOException("a text of $length bytes in an answer of $size")
            return read(input.bytes(length).decodeToString(), delay.toInt())
        }
    }

    /** Says that a status is wanted, by a client of no version, with the address as the person wrote it. Every server since 1.7 takes it. */
    private fun DataOutputStream.greet(host: String, port: Int) {
        number(GREETING)
        number(NO_VERSION)
        val name = host.encodeToByteArray()
        number(name.size)
        write(name)
        writeShort(port)
        number(WANTS_STATUS)
    }

    /** The bytes of a socket until [until], after which the next of them is a timeout. */
    private class Deadline(private val socket: Socket, private val until: Long) {
        private val from: InputStream = socket.getInputStream()

        private fun read(into: ByteArray, at: Int): Int {
            val left = (until - System.nanoTime()) / 1_000_000
            if (left <= 0) throw SocketTimeoutException("the answer took too long")
            socket.soTimeout = left.toInt().coerceAtLeast(1)
            return from.read(into, at, into.size - at).also { if (it < 0) throw EOFException("the answer was cut") }
        }

        fun bytes(count: Int): ByteArray {
            val all = ByteArray(count)
            var at = 0
            while (at < count) at += read(all, at)
            return all
        }

        fun number(): Int {
            var value = 0
            for (i in 0 until 5) {
                val byte = bytes(1)[0].toInt()
                value = value or ((byte and 0x7F) shl (7 * i))
                if (byte and 0x80 == 0) return value
            }
            throw IOException("a number longer than any")
        }
    }

    /** Nothing answered at the name as it is typed, and the record of where its server really is could not be asked for. */
    class ElsewherePerhaps(cause: IOException) : IOException("no answer at the name itself, and its record cannot be asked for here", cause)

    internal companion object {
        const val LARGEST = 1 shl 20
        private const val GREETING = 0
        private const val ASK = 0
        private const val WANTS_STATUS = 1
        private const val NO_VERSION = -1

        /** A name the game lets a player have. Servers put lines of their own among the players, which are none. */
        private val PLAYER = Regex("[A-Za-z0-9_]{1,16}")
        private const val NOBODY = "00000000-0000-0000-0000-000000000000"

        private fun packet(write: DataOutputStream.() -> Unit): ByteArray {
            val body = ByteArrayOutputStream().also { DataOutputStream(it).write() }.toByteArray()
            return ByteArrayOutputStream().also { DataOutputStream(it).run { number(body.size); write(body) } }.toByteArray()
        }

        private fun DataOutputStream.number(value: Int) {
            var left = value
            while (left and 0x7F.inv() != 0) {
                writeByte((left and 0x7F) or 0x80)
                left = left ushr 7
            }
            writeByte(left)
        }

        /** The answer [text] of a server [delay] milliseconds away. */
        fun read(text: String, delay: Int): ServerStatus.Online {
            val answer = try {
                Json.parseToJsonElement(text) as? JsonObject
            } catch (e: SerializationException) {
                throw IOException("the answer is no JSON", e)
            }
            if (answer == null) throw IOException("the answer is no status")
            val players = answer["players"] as? JsonObject
            return ServerStatus.Online(
                players = players.whole("online"),
                most = players.whole("max") ?: 0,
                named = (players?.get("sample") as? JsonArray).orEmpty().mapNotNull { player ->
                    (player as? JsonObject)?.takeIf { it.said("id") != NOBODY }?.said("name")?.takeIf(PLAYER::matches)
                }.distinct(),
                latencyMillis = delay,
            )
        }

        private fun JsonObject?.whole(key: String): Int? = (this?.get(key) as? JsonPrimitive)?.intOrNull?.coerceAtLeast(0)
        private fun JsonObject.said(key: String): String? = (get(key) as? JsonPrimitive)?.contentOrNull
    }
}
