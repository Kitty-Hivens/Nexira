package dev.hivens.worlds

import dev.hivens.nbt.Nbt
import dev.hivens.nbt.NbtCompound
import dev.hivens.nbt.NbtValue
import dev.hivens.nbt.RootCompound
import dev.hivens.packs.api.PackLaunch
import dev.hivens.worlds.api.PackWorlds
import dev.hivens.worlds.api.Shelf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.createTempDirectory
import kotlin.io.path.deleteExisting
import kotlin.io.path.outputStream
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class WorldsBookTest {

    private val dir: Path = createTempDirectory("worlds-book")
    private val folders = MutableStateFlow(mapOf("p1" to dir))
    private val launches = MutableStateFlow<Map<String, PackLaunch>>(emptyMap())

    @AfterTest
    fun cleanUp() {
        val _ = dir.toFile().deleteRecursively()
    }

    private fun TestScope.book() = WorldsBook(folders, launches, backgroundScope, StandardTestDispatcher(testScheduler)).also { runCurrent() }

    private fun play(world: String) {
        val folder = dir.resolve("saves").resolve(world).createDirectories()
        folder.resolve("level.dat").outputStream().use { Nbt.write(it, RootCompound("", NbtCompound(mapOf("Data" to NbtValue.Compound(NbtCompound(emptyMap()))))), gzipped = true) }
    }

    private fun WorldsBook.names(): List<String>? = (packs.value["p1"]?.worlds as? Shelf.Read)?.items?.map { it.name }

    @Test
    fun `a pack is there once it is asked about, unread at first`() = runTest {
        play("One")
        val book = book()
        assertEquals(emptyMap(), book.packs.value)

        book.read("p1")
        assertEquals(PackWorlds(), book.packs.value["p1"])
        runCurrent()

        assertEquals(listOf("One"), book.names())
        assertEquals(Shelf.Read(emptyList()), book.packs.value["p1"]?.servers)
    }

    @Test
    fun `a pack is read again when its game ends, and one nobody asked about is not`() = runTest {
        folders.value = mapOf("p1" to dir, "p2" to dir)
        val book = book()
        book.read("p1")
        runCurrent()
        launches.value = mapOf("p1" to PackLaunch.Running, "p2" to PackLaunch.Running)
        runCurrent()
        play("Two")
        launches.value = mapOf("p1" to PackLaunch.Stopping, "p2" to PackLaunch.Stopping)
        runCurrent()
        assertEquals(emptyList(), book.names())

        launches.value = emptyMap()
        runCurrent()

        assertEquals(listOf("Two"), book.names())
        assertEquals(setOf("p1"), book.packs.value.keys)
    }

    @Test
    fun `a server list that cannot be read leaves the worlds, and asking again starts it from nothing`() = runTest {
        play("One")
        dir.resolve("servers.dat").writeText("damaged")
        val book = book()
        book.read("p1")
        runCurrent()
        assertEquals(Shelf.Unreadable, book.packs.value["p1"]?.servers)
        assertEquals(listOf("One"), book.names())

        dir.resolve("servers.dat").deleteExisting()
        book.read("p1")
        assertEquals(Shelf.Unread, book.packs.value["p1"]?.servers)
        assertEquals(listOf("One"), book.names(), "what was read stays on screen")
        runCurrent()
        assertEquals(Shelf.Read(emptyList()), book.packs.value["p1"]?.servers)
    }

    @Test
    fun `a deleted pack leaves, and an answer still on its way does not bring it back`() = runTest {
        val book = book()
        book.read("p1")
        folders.value = emptyMap()
        runCurrent()
        assertEquals(emptyMap(), book.packs.value)
        book.read("p1")
        assertEquals(emptyMap(), book.packs.value)
    }
}
