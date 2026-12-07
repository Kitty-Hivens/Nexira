package dev.hivens.launcher.update

import dev.hivens.transfer.DigestAlgorithm
import dev.hivens.transfer.of
import dev.hivens.core.api.dto.smrt.SmrtAssetEntry
import dev.hivens.core.data.FileData
import dev.hivens.core.data.FileManifest
import dev.hivens.core.data.fileManifestOf
import dev.hivens.core.data.flatten
import java.nio.file.Files
import java.nio.file.Path

/**
 * Scans the on-disk state of a pack instance into the `current` [FileManifest]
 * the [dev.hivens.core.update.UpdateReconciler] needs. Only the [canonicalPaths]
 * (the union of the baseline's and target's declared files) are hashed -- never
 * the whole instance directory -- so worlds and other bulk user content are
 * never walked or hashed, and a file the reconcile ignores costs nothing.
 *
 * Optional-aware: an optional mod toggled off lives at `mods/<name>.disabled`,
 * and a switched-off resource or shader pack the same way beside its own name,
 * so such a path resolves to whichever variant is present. Both hold
 * identical bytes, so the recorded sha1 is the mod's either way and the reconcile
 * sees a disabled optional as present at its canonical path -- not "missing",
 * which would re-add it enabled.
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
 * The concrete relative paths under an instance dir that applying an update could
 * create, modify, or delete for a canonical file set: each canonical path, its
 * `.new` conflict sibling, and the `.disabled` variant for a mod. Bounds what a
 * snapshot captures and what a rollback may remove -- worlds and user-added files,
 * being outside the baseline/target manifests, never appear here.
 */
fun managedRealPaths(baseline: FileManifest?, target: FileManifest): Set<String> {
    val out = LinkedHashSet<String>()
    for (path in baseline?.flatten()?.keys.orEmpty() + target.flatten().keys) {
        out += path
        out += "$path.new"
        if (hasOffName(path)) out += "$path.disabled"
    }
    return out
}

/**
 * Resolves [path] under [root] to the file actually on disk, or null if absent:
 * the canonical location first, then the `.disabled` variant for a path that can
 * have one.
 * Lexically confines the result to [root]; a baseline/manifest path that escapes
 * via `..` is skipped rather than read from outside the instance.
 */
private fun locateOnDisk(root: Path, path: String): Path? {
    val canonical = root.resolve(path).normalize()
    if (!canonical.startsWith(root)) return null
    if (Files.isRegularFile(canonical)) return canonical
    if (hasOffName(path)) {
        val disabled = root.resolve("$path.disabled").normalize()
        if (disabled.startsWith(root) && Files.isRegularFile(disabled)) return disabled
    }
    return null
}

/**
 * Whether a file at [path] can be switched off by a `.disabled` name beside it: a
 * mod, or a resource or shader pack, see [SmrtAssetEntry.isPackArchive].
 */
internal fun hasOffName(path: String): Boolean =
    path.startsWith("mods/") || SmrtAssetEntry.isPackArchive(path)
