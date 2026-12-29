package dev.hivens.worlds

import dev.hivens.nbt.Nbt
import dev.hivens.nbt.NbtCompound
import dev.hivens.nbt.NbtValue
import dev.hivens.nbt.RootCompound
import dev.hivens.worlds.api.Server
import java.io.IOException
import java.nio.file.Path
import kotlin.io.path.createTempDirectory
import kotlin.io.path.outputStream
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ServerListTest {

    private val pack: Path = createTempDirectory("servers")

    @AfterTest
    fun cleanUp() {
        val _ = pack.toFile().deleteRecursively()
    }

    private fun list(file: String, vararg servers: Map<String, NbtValue>) {
        val items = servers.map { NbtValue.Compound(NbtCompound(it)) }
        val root = NbtCompound(mapOf("servers" to NbtValue.List(Nbt.TYPE_COMPOUND, items)))
        pack.resolve(file).outputStream().use { Nbt.write(it, RootCompound("", root), gzipped = false) }
    }

    private fun server(name: String, address: String) = mapOf("name" to NbtValue.String(name), "ip" to NbtValue.String(address))

    @Test
    fun `a pack with no list, and an empty list, have no servers`() {
        assertEquals(emptyList(), ServerList.read(pack))
        list("servers.dat")
        assertEquals(emptyList(), ServerList.read(pack))
    }

    @Test
    fun `the servers come in the order of the game's list, whole`() {
        list(
            "servers.dat",
            server("Second", "play.example.org:25566") + ("icon" to NbtValue.String("aWNvbg==")) + ("hidden" to NbtValue.Byte(0)),
            server("", "10.0.0.1") + ("hidden" to NbtValue.Byte(1)),
        )
        assertEquals(
            listOf(Server("Second", "play.example.org:25566", "aWNvbg=="), Server("10.0.0.1", "10.0.0.1", direct = true)),
            ServerList.read(pack),
        )
    }

    @Test
    fun `a damaged list is read from the copy the game keeps, and is no empty list where there is none`() {
        pack.resolve("servers.dat").writeText("this is not a list")
        assertFailsWith<IOException> { ServerList.read(pack) }
        list("servers.dat_old", server("Kept", "a"))
        assertEquals(listOf(Server("Kept", "a")), ServerList.read(pack))
    }
}
