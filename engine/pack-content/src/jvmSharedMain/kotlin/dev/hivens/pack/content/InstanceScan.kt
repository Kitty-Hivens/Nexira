package dev.hivens.pack.content

import dev.hivens.manifest.FileData
import dev.hivens.manifest.FileManifest
import dev.hivens.manifest.fileManifestOf
import dev.hivens.manifest.flatten
import dev.hivens.transfer.DigestAlgorithm
import dev.hivens.transfer.of
import java.nio.file.Files
import java.nio.file.Path

/**
 * What [clientDir] holds at [canonicalPaths], as the manifest an update compares with. Only those paths are
 * hashed, never the whole folder, so worlds and other bulk content are never walked, and a file the
 * comparison ignores costs nothing.
 *
 * A switched-off file counts at its own path, see [OffName]: the bytes are the same under both names, and
 * read as missing it would be added back switched on.
 */
fun scanInstanceState(clientDir: Path, canonicalPaths: Set<String>): FileManifest {
    val root = clientDir.normalize()
    val entries = LinkedHashMap<String, FileData>()
    for (path in canonicalPaths) {
        val onDisk = locateOnDisk(root, path) ?: continue
        entries[path] = FileData(sha1 = DigestAlgorithm.SHA1.of(onDisk), size = Files.size(onDisk))
    }
    return fileManifestOf(entries)
}

/**
 * The paths under an instance that applying an update could create, change or delete: each path either
 * manifest declares, its `.new` conflict sibling, and its off name where it has one. Bounds what a snapshot
 * captures and what a rollback may remove. Worlds and files the player added are in neither manifest, so
 * they never appear here.
 */
fun managedRealPaths(baseline: FileManifest?, target: FileManifest): Set<String> {
    val out = LinkedHashSet<String>()
    for (path in baseline?.flatten()?.keys.orEmpty() + target.flatten().keys) {
        out += path
        out += "$path.new"
        if (OffName.appliesTo(path)) out += OffName.of(path)
    }
    return out
}

/**
 * The file [path] is on disk under [root], by its own name first and its off name second, or null when it is
 * neither. A path that escapes [root] through `..` is skipped rather than read.
 */
private fun locateOnDisk(root: Path, path: String): Path? {
    val own = root.resolve(path).normalize()
    if (!own.startsWith(root)) return null
    if (Files.isRegularFile(own)) return own
    if (!OffName.appliesTo(path)) return null
    val off = root.resolve(OffName.of(path)).normalize()
    return off.takeIf { it.startsWith(root) && Files.isRegularFile(it) }
}
