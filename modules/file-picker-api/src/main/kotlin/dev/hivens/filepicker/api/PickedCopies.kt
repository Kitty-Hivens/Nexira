package dev.hivens.filepicker.api

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.attribute.FileTime
import java.time.Instant
import java.util.UUID
import kotlin.io.path.exists
import kotlin.io.path.isDirectory
import kotlin.io.path.listDirectoryEntries
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days

private val log = LoggerFactory.getLogger("PickedCopies")

/**
 * Picked files as files on disk, for a consumer that reads a path and not a stream. A file the platform handed over
 * with its [PickedFile.path] is used where it is, never copied and never deleted. One handed over as a stream alone,
 * which is every file a phone's document provider gives, is copied into [dir]: each pick into a folder of its own and
 * each file there under the name the person's file has, so a mod jar keeps its name and an import its extension.
 */
class PickedCopies private constructor(
    val dir: Path,
    /** How old a pick's folder is when it counts as left behind by a use that never finished, or null where none is. */
    private val abandonedAfter: Duration?,
    private val now: () -> Instant,
) {
    /**
     * [files] on disk, in the order picked, copied first where they have no path. A file that cannot be read is
     * logged and left out. A cancelled copy leaves nothing behind. The copying runs on [Dispatchers.IO].
     */
    suspend fun onDisk(files: List<PickedFile>): FilesOnDisk = withContext(Dispatchers.IO) {
        val own = files.map { file -> file.path?.let { Paths.get(it) } }
        if (own.all { it != null }) return@withContext FilesOnDisk(own.filterNotNull(), folder = null)
        abandonedAfter?.let { sweepOlderThan(it) }
        val folder = dir.resolve(UUID.randomUUID().toString())
        try {
            val paths = files.zip(own).mapIndexedNotNull { index, (file, path) ->
                path ?: copy(file, folder.resolve(index.toString()))
            }
            FilesOnDisk(paths, folder)
        } catch (e: CancellationException) {
            remove(folder)
            throw e
        }
    }

    /**
     * Deletes every pick copied here but [kept]. For a consumer whose new pick replaces what the older ones were
     * picked for, so the copies stay as many as one pick holds.
     */
    suspend fun keepOnly(kept: FilesOnDisk) = withContext(NonCancellable + Dispatchers.IO) {
        picks().filter { it != kept.folder }.forEach(::remove)
    }

    private suspend fun copy(file: PickedFile, into: Path): Path? {
        val target = into.resolve(safeName(file))
        return try {
            Files.createDirectories(into)
            file.openStream().use { input -> Files.newOutputStream(target).use { input.copyTo(it) } }
            currentCoroutineContext().ensureActive()
            target
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn("Could not copy the picked file {}", file.name, e)
            remove(into)
            null
        }
    }

    private fun sweepOlderThan(age: Duration) {
        val cutoff = FileTime.from(now().minusMillis(age.inWholeMilliseconds))
        picks().filter { folder -> runCatching { Files.getLastModifiedTime(folder) < cutoff }.getOrDefault(false) }.forEach(::remove)
    }

    private fun picks(): List<Path> =
        if (dir.isDirectory()) runCatching { dir.listDirectoryEntries().filter { it.isDirectory() } }.getOrDefault(emptyList()) else emptyList()

    companion object {
        /**
         * Copies for one use, a pack import, a skin upload or mods added to a pack, which the caller discards once
         * that use is over. A folder older than a day was left by a use that never finished, the process stopped
         * mid way, and the next copy clears it.
         */
        fun scratch(dataDir: Path, now: () -> Instant = Instant::now): PickedCopies =
            PickedCopies(dataDir.resolve("cache").resolve("picked"), abandonedAfter = 1.days, now = now)

        /**
         * Copies the audio queue plays later, for as long as the queue holds them, a restart included since the
         * queue is kept. A pick replaces the queue, so the picker keeps only its newest pick through [keepOnly].
         */
        fun audio(dataDir: Path): PickedCopies =
            PickedCopies(dataDir.resolve("cache").resolve("picked-audio"), abandonedAfter = null, now = Instant::now)
    }
}

/**
 * What [PickedCopies.onDisk] gives back: a path for each file it could read, and the folder its copies are in, null
 * where every file had a path of its own.
 */
class FilesOnDisk internal constructor(val paths: List<Path>, internal val folder: Path?) {
    /** Deletes the copies, the person's own files left where they are. Runs to the end in a cancelled caller too. */
    suspend fun discard() {
        val folder = folder ?: return
        withContext(NonCancellable + Dispatchers.IO) { remove(folder) }
    }
}

/**
 * The person's file name as one entry of a folder: what follows its last separator, where that is not empty, `.` or
 * `..`, and otherwise `picked` with the file's extension, which is what a reader of the folder sorts a file by.
 */
internal fun safeName(file: PickedFile): String {
    fun bare(text: String) = text.substringAfterLast('/').substringAfterLast('\\')
    val name = bare(file.name)
    if (name.isNotBlank() && name != "." && name != "..") return name
    val extension = bare(file.extension).trimStart('.')
    return if (extension.isBlank()) "picked" else "picked.$extension"
}

// Copies are files written here and never marked read-only, so a plain walk deletes them.
private fun remove(folder: Path) {
    runCatching {
        if (folder.exists()) Files.walk(folder).use { paths -> paths.sorted(Comparator.reverseOrder()).forEach(Files::deleteIfExists) }
    }.onFailure { log.warn("Could not delete the picked copies in {}", folder, it) }
}
