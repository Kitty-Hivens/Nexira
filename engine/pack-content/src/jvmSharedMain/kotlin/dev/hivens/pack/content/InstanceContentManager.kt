package dev.hivens.pack.content

import dev.hivens.files.resolveWithinRoot
import dev.hivens.files.DirectoryLock
import dev.hivens.files.fileOpRetry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlin.io.path.name

/**
 * Direct file operations on an instance's own content folders, whatever
 * source the pack came from. Switching is a rename to the off name and back, see
 * [OffName]. Whether the pack lets the player touch a file is the caller's to ask.
 */
class InstanceContentManager {

    private val log = LoggerFactory.getLogger(InstanceContentManager::class.java)

    /**
     * Flip a content item on/off by adding or removing the `.disabled` suffix.
     *
     * With both names on disk, the loadable one is the item: it is what the game
     * reads and what the scanner shows. An atomic move replaces its target, so
     * enabling used to put the stale `.disabled` copy over the jar in use. Enabling
     * now leaves a jar already under the loadable name alone, and disabling moves
     * that jar over the leftover, which is the one of the two nobody was looking at.
     */
    suspend fun setEnabled(instanceDir: Path, kind: ContentKind, fileName: String, enabled: Boolean) =
        withContext(Dispatchers.IO) {
            DirectoryLock.withLock(instanceDir) {
                val dir = instanceDir.resolve(kind.folderName())
                val on = dir.resolve(fileName)
                val off = dir.resolve(OffName.of(fileName))
                runCatching {
                    fileOpRetry("toggle $fileName") {
                        if (enabled) {
                            if (Files.exists(off) && !Files.exists(on)) Files.move(off, on, StandardCopyOption.ATOMIC_MOVE)
                        } else {
                            if (Files.exists(on)) Files.move(on, off, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
                        }
                    }
                }.onFailure { log.warn("Toggle {} ({}) failed: {}", fileName, enabled, it.message) }
            }
        }

    /** Remove the item, whether currently enabled or `.disabled`. */
    suspend fun delete(instanceDir: Path, kind: ContentKind, fileName: String) =
        withContext(Dispatchers.IO) {
            DirectoryLock.withLock(instanceDir) {
                val dir = instanceDir.resolve(kind.folderName())
                runCatching {
                    fileOpRetry("delete $fileName") {
                        Files.deleteIfExists(dir.resolve(fileName))
                        Files.deleteIfExists(dir.resolve(OffName.of(fileName)))
                    }
                }.onFailure { log.warn("Delete {} failed: {}", fileName, it.message) }
            }
        }

    /**
     * Put [source] in place of [oldFileName], carrying the old file's on/off
     * state onto the new one.
     *
     * Order matters and is deliberate: the replacement is moved in FIRST, the
     * old file removed after. The other way round, a move that fails after the
     * delete leaves the instance without a mod it had a second ago and nothing
     * to put back. This way the worst case is the pair coexisting for the length
     * of one retry loop, which the rescan then shows and which the caller
     * reports as a failed update rather than a silent loss.
     *
     * A disabled item stays disabled: a player who turned a mod off and then
     * updated the folder did not ask for it back.
     */
    suspend fun replace(
        instanceDir: Path,
        kind: ContentKind,
        oldFileName: String,
        source: Path,
        newFileName: String,
        enabled: Boolean,
    ): Boolean = withContext(Dispatchers.IO) {
        DirectoryLock.withLock(instanceDir) {
            val dir = instanceDir.resolve(kind.folderName())
            // The new name comes from a catalogue's answer, so it is held to what
            // [place] holds a name to: a bare file name, which a loader reads from
            // this folder and from nowhere below it.
            val target = runCatching {
                require(isBareFileName(newFileName)) { "not a bare file name" }
                resolveWithinRoot(dir, if (enabled) newFileName else OffName.of(newFileName))
            }.getOrElse {
                log.warn("Refusing to replace {} with {}: {}", oldFileName, newFileName, it.message)
                val _ = runCatching { Files.deleteIfExists(source) }
                return@withLock false
            }
            runCatching {
                Files.createDirectories(dir)
                fileOpRetry("install $newFileName") {
                    Files.move(source, target, StandardCopyOption.REPLACE_EXISTING)
                }
                newFileName == oldFileName || retired(dir, kind, oldFileName, target)
            }.getOrElse {
                log.warn("Replacing {} with {} failed: {}", oldFileName, newFileName, it.message)
                // The replacement never landed anywhere the game would load it,
                // so take the scratch copy down with the failure.
                val _ = runCatching { Files.deleteIfExists(source) }
                false
            }
        }
    }

    /**
     * Whether [oldFileName] gave its place to [placed]. A game that runs holds the file on Windows. An old pack may then
     * stay beside the new one, which does nothing until it is selected, while two of one mod do not start, so there the
     * new one goes.
     */
    private fun retired(dir: Path, kind: ContentKind, oldFileName: String, placed: Path): Boolean = runCatching {
        val _ = fileOpRetry("retire $oldFileName") {
            Files.deleteIfExists(dir.resolve(oldFileName))
            Files.deleteIfExists(dir.resolve(OffName.of(oldFileName)))
        }
    }.fold({ true }) {
        log.warn("{} is in place and {} could not be removed: {}", placed.fileName, oldFileName, it.toString())
        if (kind == ContentKind.Mod) {
            val _ = runCatching { Files.deleteIfExists(placed) }
        }
        kind != ContentKind.Mod
    }

    /**
     * Move [source] into the [kind] folder as [fileName], on or off as [enabled]
     * says. True when it landed.
     *
     * A new file only. A name already on disk under either state is somebody
     * else's file, and it is left alone and the move refused rather than put over
     * it: [replace] is the operation for a file that is meant to go. The name comes
     * from a catalogue's answer, so it has to be a bare file name, not a path. A
     * refused or failed move takes [source] down with it.
     */
    suspend fun place(
        instanceDir: Path,
        kind: ContentKind,
        source: Path,
        fileName: String,
        enabled: Boolean,
    ): Boolean = withContext(Dispatchers.IO) {
        DirectoryLock.withLock(instanceDir) {
            val dir = instanceDir.resolve(kind.folderName())
            val target = runCatching {
                require(isBareFileName(fileName)) { "not a bare file name" }
                resolveWithinRoot(dir, if (enabled) fileName else OffName.of(fileName))
            }.getOrElse {
                log.warn("Refusing to place {}: {}", fileName, it.message)
                val _ = runCatching { Files.deleteIfExists(source) }
                return@withLock false
            }
            if (Files.exists(dir.resolve(fileName)) || Files.exists(dir.resolve(OffName.of(fileName)))) {
                log.warn("Refusing to place {}: the name is taken", fileName)
                val _ = runCatching { Files.deleteIfExists(source) }
                return@withLock false
            }
            runCatching {
                Files.createDirectories(dir)
                fileOpRetry("place $fileName") {
                    Files.move(source, target, StandardCopyOption.ATOMIC_MOVE)
                }
                true
            }.getOrElse {
                log.warn("Placing {} failed: {}", fileName, it.message)
                val _ = runCatching { Files.deleteIfExists(source) }
                false
            }
        }
    }

    /**
     * Copy [sources] into the instance's [kind] folder, skipping a name that
     * already exists so an accidental re-add never clobbers an installed file.
     * Returns how many landed.
     *
     * Staged beside the target and moved into place. Copied straight to the final
     * name, an interrupted copy published a truncated jar there, the retry then
     * failed on the file it had just made, and adding the same file again was
     * skipped as already present: the broken copy stayed for good.
     */
    suspend fun addFiles(instanceDir: Path, kind: ContentKind, sources: List<Path>): Int =
        withContext(Dispatchers.IO) {
            DirectoryLock.withLock(instanceDir) {
                val dir = instanceDir.resolve(kind.folderName())
                Files.createDirectories(dir)
                sources.count { src ->
                    val target = dir.resolve(src.name)
                    val staged = dir.resolve(".${src.name}$STAGING_SUFFIX")
                    runCatching {
                        if (Files.exists(target)) {
                            false
                        } else {
                            fileOpRetry("add ${src.name}") {
                                Files.copy(src, staged, StandardCopyOption.REPLACE_EXISTING)
                                Files.move(staged, target, StandardCopyOption.ATOMIC_MOVE)
                            }
                            true
                        }
                    }.getOrElse {
                        log.warn("Add {} failed: {}", src, it.message)
                        val _ = runCatching { Files.deleteIfExists(staged) }
                        false
                    }
                }
            }
        }

    private companion object {
        /** Not an archive name, so neither the scanner nor a loader reads a copy in progress. */
        const val STAGING_SUFFIX = ".nexira-adding"
    }
}

/** A name that stays in the folder it is resolved against: no separator, and not `.` or `..`. */
fun isBareFileName(name: String): Boolean =
    name.isNotBlank() && name != "." && name != ".." && '/' !in name && '\\' !in name
