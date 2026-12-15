package dev.hivens.app.files

import dev.hivens.files.AtomicFiles
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path

/**
 * The person's own choice of folder, as `key=value` lines in [file], which stands in the home folder of every system:
 * it is read to find the folder, so it cannot lie in it.
 *
 * A line that is no `key=value` is passed over, and one that begins with `#` is as well and does not survive a write.
 *
 * Written whole or not at all. Truncated half way, it lost the choice, and the launcher came up on the system's own
 * folder with nothing of the person's in it.
 */
internal class FolderConf(private val file: Path) {
    // Made on first use: this is read before the log has a file, and a logger made then opens it in the wrong place.
    private val log by lazy { LoggerFactory.getLogger(FolderConf::class.java) }

    fun read(): Map<String, String> {
        if (!Files.exists(file)) return emptyMap()
        return try {
            Files.readAllLines(file).map(String::trim).filter { !it.startsWith("#") && it.indexOf('=') > 0 }
                .associate { it.substringBefore('=').trim() to it.substringAfter('=').trim() }
        } catch (e: Exception) {
            log.warn("Failed to read {}: {}", file, e.message)
            emptyMap()
        }
    }

    fun write(values: Map<String, String>) {
        try {
            file.parent?.let(Files::createDirectories)
            val lines = values.filterValues { it.isNotBlank() }.toSortedMap().map { (key, value) -> "$key=$value" }
            AtomicFiles.writeString(file, lines.joinToString(System.lineSeparator()) + System.lineSeparator())
        } catch (e: Exception) {
            log.warn("Failed to write {}: {}", file, e.message)
        }
    }

    /** Reads, changes and writes as one step. */
    @Synchronized
    fun update(change: (MutableMap<String, String>) -> Unit) = write(read().toMutableMap().also(change))

    companion object {
        /** The folder chosen. */
        const val FOLDER = "data-dir"

        /** A move asked for and not made yet, from where and to where. */
        const val PENDING_SOURCE = "data-dir-pending-source"
        const val PENDING_TARGET = "data-dir-pending-target"

        /** What a finished move could not delete of the old folder, until a start manages to. */
        const val STALE_SOURCE = "data-dir-stale-source"
    }
}
