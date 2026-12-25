package dev.hivens.packs.api

/**
 * One build of a pack, whatever source published it.
 *
 * A null field is one the source does not publish: null [modsCount] is not known, where zero is none.
 * [fingerprint] hashes the files a build ships, so two builds with equal non-null fingerprints carry the
 * same files.
 */
data class PackBuild(
    /** The build's label, as a player reads it. Not always unique within a pack, see [key]. */
    val versionNumber: String,
    /** The release channel as the source spells it, read with the catalogue's `VersionChannel.of`. */
    val versionType: String? = null,
    /** RFC 3339. */
    val datePublished: String? = null,
    val fingerprint: String? = null,
    /** Release notes in CommonMark, in the reader's language where the source wrote several. */
    val changelog: String? = null,
    val modsCount: Int? = null,
    val assetsCount: Int? = null,
    /** What the build runs on, where the source says so without its archive being read. */
    val minecraftVersion: String? = null,
    val loaderName: String? = null,
    /** What every file of the build costs to download. */
    val sizeBytes: Long? = null,
    /** The source's own id for the build. Null where the label is unique and is the identity. */
    val id: String? = null,
    /** Whether the source serves this build as its latest, which need not be the newest it lists. Read through [latest]. */
    val servedAsLatest: Boolean = false,
) {
    /**
     * What identifies the build: [id] where the source has one, the label otherwise. A source may publish
     * several builds under one label, one per loader, so anything telling two builds apart reads this.
     */
    val key: String get() = id ?: versionNumber
}

/** The build a pack that follows its source is moved to: the one the source points at, or the first of the listing where it points at none. */
fun List<PackBuild>.latest(): PackBuild? = firstOrNull { it.servedAsLatest } ?: firstOrNull()
