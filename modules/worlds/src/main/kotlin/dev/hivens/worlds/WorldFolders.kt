package dev.hivens.worlds

import dev.hivens.nbt.Nbt
import dev.hivens.nbt.NbtCompound
import dev.hivens.worlds.api.GameMode
import dev.hivens.worlds.api.World
import org.slf4j.LoggerFactory
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name

/** The worlds under a pack's `saves`. */
internal object WorldFolders {
    private val log = LoggerFactory.getLogger(WorldFolders::class.java)

    /** The worlds of the pack in [pack], the last played first. Throws where `saves` itself cannot be listed. */
    fun read(pack: Path): List<World> {
        val saves = pack.resolve("saves")
        if (!saves.exists()) return emptyList()
        return saves.listDirectoryEntries().filter { it.isDirectory() }.mapNotNull(::world)
            .sortedWith(compareByDescending<World> { it.lastPlayedEpochMillis ?: 0L }.thenBy { it.name })
    }

    /** The world in [folder], or null where the folder is no world. */
    private fun world(folder: Path): World? {
        // The game writes the new file, moves the old one aside and only then the new one in, so either can be missing.
        val files = listOf("level.dat", "level.dat_old").map(folder::resolve).filter { it.isRegularFile() }
        if (files.isEmpty()) return null
        val icon = folder.resolve("icon.png").takeIf { it.isRegularFile() }?.toAbsolutePath()?.toString()
        val data = files.firstNotNullOfOrNull(::data) ?: return World(folder.name, folder.name, icon = icon, readable = false)
        return World(
            folder = folder.name,
            name = data.string("LevelName")?.takeIf { it.isNotBlank() } ?: folder.name,
            lastPlayedEpochMillis = data.long("LastPlayed")?.takeIf { it > 0L },
            mode = data.int("GameType")?.let(GameMode.entries::getOrNull),
            // Worlds from before 1.9 do not say.
            gameVersion = data.compound("Version")?.string("Name"),
            icon = icon,
        )
    }

    private fun data(file: Path): NbtCompound? = try {
        Files.newInputStream(file).use { Nbt.read(it) }.value.compound("Data").also { if (it == null) log.warn("{} holds no world", file) }
    } catch (e: IOException) {
        log.warn("{} could not be read", file, e)
        null
    }
}
