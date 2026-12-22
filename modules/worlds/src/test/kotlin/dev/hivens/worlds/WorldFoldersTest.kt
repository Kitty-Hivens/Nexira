package dev.hivens.worlds

import dev.hivens.nbt.Nbt
import dev.hivens.nbt.NbtCompound
import dev.hivens.nbt.NbtValue
import dev.hivens.nbt.RootCompound
import dev.hivens.worlds.api.GameMode
import dev.hivens.worlds.api.World
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.createTempDirectory
import kotlin.io.path.moveTo
import kotlin.io.path.outputStream
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WorldFoldersTest {

    private val pack: Path = createTempDirectory("worlds")

    @AfterTest
    fun cleanUp() {
        val _ = pack.toFile().deleteRecursively()
    }

    private fun world(folder: String, vararg data: Pair<String, NbtValue>): Path {
        val dir = pack.resolve("saves").resolve(folder).createDirectories()
        val root = NbtCompound(mapOf("Data" to NbtValue.Compound(NbtCompound(linkedMapOf(*data)))))
        dir.resolve("level.dat").outputStream().use { Nbt.write(it, RootCompound("", root), gzipped = true) }
        return dir
    }

    private fun played(at: Long) = "LastPlayed" to NbtValue.Long(at)

    @Test
    fun `a pack that was never played has no worlds`() = assertEquals(emptyList(), WorldFolders.read(pack))

    @Test
    fun `a world is read as its file says`() {
        val dir = world(
            "New World", "LevelName" to NbtValue.String("Base"), played(1716639082000L), "GameType" to NbtValue.Int(1),
            "Version" to NbtValue.Compound(NbtCompound(mapOf("Name" to NbtValue.String("1.20.1")))),
        )
        val icon = dir.resolve("icon.png").apply { writeText("picture") }

        assertEquals(listOf(World("New World", "Base", 1716639082000L, GameMode.Creative, "1.20.1", icon.toString())), WorldFolders.read(pack))
    }

    @Test
    fun `what a file does not say is not made up`() {
        world("Old", "GameType" to NbtValue.Int(9), played(0L))
        assertEquals(listOf(World("Old", "Old")), WorldFolders.read(pack))
    }

    @Test
    fun `the last played world is first`() {
        world("Old", played(100L))
        world("Newest", played(999L))
        world("Middle", played(500L))
        assertEquals(listOf("Newest", "Middle", "Old"), WorldFolders.read(pack).map { it.folder })
    }

    @Test
    fun `a folder with no world in it is left out`() {
        pack.resolve("saves/Backup/region").createDirectories()
        Files.writeString(pack.resolve("saves/readme.txt"), "")
        assertEquals(emptyList(), WorldFolders.read(pack))
    }

    @Test
    fun `a damaged world is read from the copy the game keeps`() {
        for (left in listOf(true, false)) {
            val dir = world("W$left", "LevelName" to NbtValue.String("Kept"))
            dir.resolve("level.dat").moveTo(dir.resolve("level.dat_old"))
            if (left) dir.resolve("level.dat").writeText("this is not a world")
        }
        assertEquals(listOf("Kept", "Kept"), WorldFolders.read(pack).map { it.name })
    }

    @Test
    fun `a world that cannot be read at all is still listed, and takes no other with it`() {
        world("Good", played(5L))
        world("Bad").resolve("level.dat").writeText("this is not a world")
        assertEquals(listOf(World("Good", "Good", 5L), World("Bad", "Bad", readable = false)), WorldFolders.read(pack))
        assertTrue(WorldFolders.read(pack).first().readable)
    }
}
