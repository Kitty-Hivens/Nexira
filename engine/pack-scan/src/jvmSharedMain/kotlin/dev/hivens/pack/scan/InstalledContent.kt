package dev.hivens.pack.scan

import dev.hivens.pack.content.ContentKind
import dev.hivens.pack.content.OffName
import dev.hivens.pack.content.folderName
import java.nio.file.Path

/**
 * One installed content item, read from the instance's own folders and not from a
 * pack manifest. [fileName] is the on-disk name with any `.disabled` suffix
 * stripped, so a toggle is just a rename. [iconBytes] is the icon extracted from
 * the archive (fabric `icon`, forge `logoFile`, resource-pack `pack.png`) or null.
 * [homepageUrl] / [license] / [authors] / [dependencies] come from the archive's
 * own metadata, which the details view reads before it asks any catalogue.
 */
class InstalledContent(
    val kind: ContentKind,
    val fileName: String,
    val displayName: String,
    val version: String?,
    val description: String?,
    val enabled: Boolean,
    val iconBytes: ByteArray?,
    val sizeBytes: Long,
    val homepageUrl: String? = null,
    val license: String? = null,
    val authors: List<String> = emptyList(),
    val dependencies: List<String> = emptyList(),
    /**
     * Every loader whose manifest this archive carries.
     *
     * A list, because a great many mods ship ONE jar that declares both a
     * `fabric.mod.json` and a `neoforge.mods.toml`, and naming only the one that
     * happened to be read first called a Fabric mod sitting in a Fabric pack a
     * NeoForge mod. What the archive declares is what this reports. Whether a
     * loader can actually run it is the loader's verdict, not ours.
     */
    val loaders: List<String> = emptyList(),
    /**
     * The game versions the archive names, as it names them.
     *
     * Also a list: Fabric declares `depends.minecraft` as a set of alternatives
     * ("1.21" OR "1.21.1"), and taking the first turned a mod built for the pack's
     * own version into one built for the version before it. Forge and NeoForge
     * declare a single range instead, which is one entry.
     */
    val gameVersions: List<String> = emptyList(),
    /**
     * The mod ids this archive puts in the game, with their versions: its own, the
     * ones it declares it provides, and those of the jars nested inside it. What a
     * requirement elsewhere is checked against, see [dependencyIssues].
     */
    val provides: List<ProvidedMod> = emptyList(),
    /** What this archive cannot run without, with the versions it accepts. */
    val requires: List<ModRequirement> = emptyList(),
) {
    // Identity for Compose list diffing excludes the icon bytes (a fresh array
    // each scan would otherwise read as a change). The file name and state are what
    // a row renders on, plus what the project page renders, which is
    // why the loaders and the game versions are in here too.
    override fun equals(other: Any?): Boolean =
        other is InstalledContent &&
            kind == other.kind && fileName == other.fileName &&
            enabled == other.enabled && version == other.version &&
            loaders == other.loaders && gameVersions == other.gameVersions
    override fun hashCode(): Int =
        (((((kind.hashCode() * 31 + fileName.hashCode()) * 31) + enabled.hashCode()) * 31 +
            (version?.hashCode() ?: 0)) * 31 + loaders.hashCode()) * 31 + gameVersions.hashCode()
}

/**
 * A scan that also says what it could not read: archives in the content folders
 * whose metadata did not parse, which [InstanceContentScanner.scan] logs and drops.
 * The game still loads such a file, so a question about the whole folder, such as
 * whether a project is already installed, is unanswerable while one is there.
 */
class ScanReport(val items: List<InstalledContent>, val unreadable: List<Path>)

/** Where this item actually sits under [instanceDir], disabled suffix and all. */
fun InstalledContent.pathIn(instanceDir: Path): Path =
    instanceDir.resolve(kind.folderName())
        .resolve(if (enabled) fileName else OffName.of(fileName))
