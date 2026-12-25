package dev.hivens.packs.api

import kotlinx.serialization.Serializable

/** What one build of a pack puts into the pack's folder, file by file, as its source says. Read through [SourcePackWork.contents]. */
@Serializable
data class BuildContents(
    val entries: List<BuildEntry>,
    /** What the build runs on, or null where the source does not say. */
    val runsOn: CachedManifestSnapshot? = null,
    /** The same for two builds that hold the same files, or null where the source gives none. */
    val fingerprint: String? = null,
) {
    /** [entries] by [BuildEntry.path]. */
    val byPath: Map<String, BuildEntry> by lazy { entries.associateBy { it.path } }

    /** The mods a person may switch off, in the build's order. */
    val optional: List<BuildEntry> get() = entries.filter { it.switchable }
}

/** One file of a build. */
@Serializable
data class BuildEntry(
    /** Where the file lies under the pack's folder, with forward slashes: `mods/sodium-0.6.jar`. */
    val path: String,
    /** The file's name from build to build, which [path] mostly is not, since it carries the version. A choice about it is kept under this. */
    val key: String,
    /** The names a choice about it was kept under before, read so that it is not lost. */
    val formerKeys: List<String> = emptyList(),
    val sha1: String,
    val size: Long,
    /** Whether the build works without it. Only a mod is switched off for that, see [switchable]. */
    val optional: Boolean = false,
    /** Whether a [switchable] one is on before anybody chose. */
    val defaultOn: Boolean = true,
    /** Entries with one role stand in for each other, and one of them is on at a time: a recipe viewer, say. */
    val role: String? = null,
    /** The paths of the entries it does not work without. */
    val requires: List<String> = emptyList(),
    /** The paths of the entries it cannot run beside. One side naming the other is enough. */
    val excludes: List<String> = emptyList(),
    /** What it is called, or null where the source has no more than the file's name. */
    val title: String? = null,
    val about: String? = null,
    /** The version of what is in the file, or null where the source does not know it. */
    val version: String? = null,
    val iconUrl: String? = null,
    /** The project the file is published by, or null where it is the pack's own. */
    val project: EntryProject? = null,
    /** Where it is needed, or null where the source does not say. */
    val side: EntrySide? = null,
) {
    /** The file's name without its folder. */
    val fileName: String get() = path.substringAfterLast('/')

    val label: String get() = title?.takeIf { it.isNotBlank() } ?: fileName

    val isMod: Boolean get() = path.startsWith(MODS)

    /** Whether a person may switch it off: an [optional] mod. Resource and shader packs are selected in the game, and any other file is on. */
    val switchable: Boolean get() = optional && isMod
}

private const val MODS = "mods/"

/** A project in a catalogue, [id] at the source with the id [source]. */
@Serializable
data class EntryProject(val source: String, val id: String)

/** Where a file of a build is needed. For a person to read: nothing is decided by it. */
@Serializable
enum class EntrySide { Client, Server, Both, Coremod }

/** Reads what the builds of a source's packs contain, see [SourcePackWork.contents]. Over the network where the source has to, and a failure is thrown. */
fun interface BuildReader {
    /** The contents of the build [build] of the pack [packId], or of its latest where null. */
    suspend fun read(packId: String, build: String?): BuildContents

    /** What the build [to] changed since [from]. A source that knows more of the two than their files answers with it. */
    suspend fun changes(packId: String, from: String, to: String): BuildChanges = read(packId, to).changesSince(read(packId, from))
}
