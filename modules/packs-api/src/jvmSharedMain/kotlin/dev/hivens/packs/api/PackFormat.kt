package dev.hivens.packs.api

import dev.hivens.module.api.ModuleContribution
import dev.hivens.services.LevelServices
import java.io.EOFException
import java.nio.file.Path
import java.util.zip.ZipException

/**
 * A format a pack is kept in as a file: a `.mrpack`, an export of CurseForge. One for each format, brought by the module
 * that knows it, and the packs module names none. A build that brings none of them imports no file.
 */
interface PackFormatContribution : ModuleContribution {
    /** What the names of its files end in, without the dot and in lower case, for whoever asks the person for a file. */
    val endings: List<String>

    /** What reads the format. [services] are the app level's, as the module that brings it sees them. Asked for at every import. */
    fun open(services: LevelServices): PackFormat
}

/** Reads the packs of one format. */
interface PackFormat {
    /**
     * Whether [file] is one of its own, told by what is inside and not by its name. Of two formats that both say so the one
     * with the ending of the file among its own is taken. Throws [PackArchiveRefused] for a file too damaged to tell. Blocking.
     */
    fun holds(file: Path): Boolean

    /**
     * Installs the pack in [file] and answers its record, which it has put into the store. [onReserveDir] is told the folder
     * before it exists, so what stops the install knows what to remove. Throws [PackArchiveRefused] for a file that is at fault itself.
     */
    suspend fun install(
        file: Path,
        onReserveDir: (Path) -> Unit = {},
        progress: (current: Int, total: Int, filename: String) -> Unit = { _, _, _ -> },
    ): PackInstance
}

/** [read] of the archive called [name], where bytes that do not read as an archive's are its damage and not a failure of the disk. */
inline fun <T> readingArchive(name: String, read: () -> T): T = try {
    read()
} catch (e: ZipException) {
    throw PackArchiveRefused(ArchiveFault.Damaged, "'$name' is damaged: ${e.message}", e)
} catch (e: EOFException) {
    throw PackArchiveRefused(ArchiveFault.Damaged, "'$name' is cut short: ${e.message}", e)
}
