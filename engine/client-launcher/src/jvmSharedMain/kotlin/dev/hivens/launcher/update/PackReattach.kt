package dev.hivens.launcher.update

import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackReference
import dev.hivens.packs.api.ReattachConfirmation
import dev.hivens.packs.api.ReattachPreview
import dev.hivens.packs.api.ReattachPreviewStaleException
import dev.hivens.packs.api.ReattachUnreadableException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path

/**
 * Refuses a reattach whose fresh measurement is not the one the player confirmed.
 * Called before the first write.
 */
internal fun ReattachPreview.requireConfirmed(confirmed: ReattachConfirmation, instanceId: String) {
    if (build != confirmed.build || fingerprint != confirmed.fingerprint) throw ReattachPreviewStaleException(instanceId)
    if (unreadable.isNotEmpty()) throw ReattachUnreadableException(instanceId, unreadable)
}

/**
 * The source's own choice of build for a reattach: the build the pack is pinned
 * to when its player stopped following the latest and the source still has it,
 * otherwise the latest.
 *
 * [PackInstance.pinnedPackVersion] always names the installed build, so it is a
 * pin only once [PackInstance.followLatest] is off. [isListed] says whether the
 * source still serves a build.
 */
internal suspend fun PackInstance.reattachPin(isListed: suspend (String) -> Boolean): String? {
    if (followLatest) return null
    val pin = installedBuildKey ?: pinnedPackVersion ?: return null
    return pin.takeIf { isListed(it) }
}

/**
 * This record back on [source] at [version]: the source restored as the pack's
 * reference and the fork note dropped. The build fields are the caller's, taken
 * from the build it placed, the way an install takes them.
 */
internal fun PackInstance.backOn(source: PackReference, version: String?): PackInstance =
    copy(packRef = source.copy(version = version ?: source.version), forkedFrom = null)

/**
 * [paths] relative to [clientDir], each folder among them replaced by everything
 * under it: its files, its subfolders, empty ones included, and its links, taken as
 * links. A snapshot of a reattach has to give a removed mod folder back whole, and
 * a link the reattach removes is the link, never what it points at.
 */
internal fun filesUnder(clientDir: Path, paths: Collection<String>): Set<String> {
    val root = clientDir.normalize()
    val out = LinkedHashSet<String>()
    for (rel in paths) {
        val path = root.resolve(rel).normalize()
        if (!path.startsWith(root)) continue
        if (Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
            Files.walk(path).use { walk ->
                walk.forEach { out += root.relativize(it).joinToString("/") }
            }
        } else {
            out += rel
        }
    }
    return out
}

/**
 * Where a reattach keeps the source build's archive between its preview and its
 * apply, for a source that publishes a build as one: under the data directory
 * rather than the system's temporary one, which is memory on many systems, and
 * per instance, so deleting the instance can take it.
 */
fun reattachArchiveDir(dataDir: Path, instanceDirName: String): Path =
    reattachArchiveRoot(dataDir).resolve(instanceDirName)

/** Where every instance's [reattachArchiveDir] sits, swept at startup since no reattach outlives its process. */
fun reattachArchiveRoot(dataDir: Path): Path = dataDir.resolve("downloads").resolve("reattach")
