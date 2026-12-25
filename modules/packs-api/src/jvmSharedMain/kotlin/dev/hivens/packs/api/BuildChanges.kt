package dev.hivens.packs.api

/** What one build of a pack changed since another. */
data class BuildChanges(
    /** The files that differ, those changed, then those added, then those gone, each by name. */
    val entries: List<EntryChange>,
    /** What the earlier build runs on and what the later one does, null where the source does not say. */
    val ranOn: CachedManifestSnapshot? = null,
    val runsOn: CachedManifestSnapshot? = null,
)

/** How one file differs between two builds. */
sealed interface EntryChange {
    /** The entry to show: the later build's where it has one. */
    val entry: BuildEntry

    data class Updated(val from: BuildEntry, override val entry: BuildEntry) : EntryChange

    data class Added(override val entry: BuildEntry) : EntryChange

    data class Removed(override val entry: BuildEntry) : EntryChange
}

/**
 * What this build changed since [from].
 *
 * A mod is followed by its key, and one whose key moved with its version by the name of its file without the version, where
 * that name is one mod's alone on both sides. Any other file is followed by its path. Two builds with one fingerprint hold
 * the same files.
 */
fun BuildContents.changesSince(from: BuildContents): BuildChanges {
    val changes = when {
        fingerprint != null && fingerprint == from.fingerprint -> emptyList()
        else -> modChanges(from.entries.filter { it.isMod }, entries.filter { it.isMod }) +
            fileChanges(from.entries.filterNot { it.isMod }, entries.filterNot { it.isMod })
    }
    return BuildChanges(changes, from.runsOn, runsOn)
}

private fun modChanges(from: List<BuildEntry>, to: List<BuildEntry>): List<EntryChange> {
    val before = from.associateBy { it.key }
    val after = to.mapTo(HashSet()) { it.key }
    val changed = to.mapNotNull { entry -> before[entry.key]?.takeUnless { it.holdsTheSameAs(entry) && it.path == entry.path }?.let { EntryChange.Updated(it, entry) } }
    val added = to.filter { it.key !in before }.groupBy { nameWithoutVersion(it.fileName) }
    val removed = from.filter { it.key !in after }.groupBy { nameWithoutVersion(it.fileName) }
    val renamed = added.keys.filter { added.getValue(it).size == 1 && removed[it]?.size == 1 }
    return (changed + renamed.map { EntryChange.Updated(removed.getValue(it).single(), added.getValue(it).single()) }).byName() +
        (added - renamed.toSet()).values.flatten().map { EntryChange.Added(it) }.byName() +
        (removed - renamed.toSet()).values.flatten().map { EntryChange.Removed(it) }.byName()
}

private fun fileChanges(from: List<BuildEntry>, to: List<BuildEntry>): List<EntryChange> {
    val before = from.associateBy { it.path }
    val after = to.mapTo(HashSet()) { it.path }
    return to.mapNotNull { entry -> before[entry.path]?.takeUnless { it.holdsTheSameAs(entry) }?.let { EntryChange.Updated(it, entry) } }.byName() +
        to.filter { it.path !in before }.map { EntryChange.Added(it) }.byName() +
        from.filter { it.path !in after }.map { EntryChange.Removed(it) }.byName()
}

private fun BuildEntry.holdsTheSameAs(other: BuildEntry) = sha1.equals(other.sha1, ignoreCase = true)

private fun List<EntryChange>.byName(): List<EntryChange> = sortedBy { (if (it.entry.isMod) it.entry.label else it.entry.path).lowercase() }

private val VERSION_ON = Regex("[-_]v?\\d.*$")

/** The file name without its extension, the mark of a Minecraft version and what follows the first version in it. */
internal fun nameWithoutVersion(fileName: String): String =
    fileName.removeSuffix(".jar").removeSuffix(".zip").substringBefore("-mc").substringBefore("_mc").replace(VERSION_ON, "").lowercase().trim()
        .ifBlank { fileName.lowercase() }
