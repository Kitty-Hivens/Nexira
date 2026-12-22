package dev.hivens.packs.api

import dev.hivens.manifest.FileManifest
import kotlinx.serialization.Serializable
import java.nio.file.Path

/**
 * One pack as the launcher keeps it: what it was installed from, where its files are, what it is pinned to and
 * what the person has set on it.
 *
 * This is the record, and it is what a source module's work is written against: an install answers with one, and
 * an update, a repair and a reattach each take one. A widget reads [PackView] instead, which is a copy of the
 * same pack in the words a person is shown.
 *
 * Two installations of one pack are allowed, so the record's identity is its own [id], a UUID as a string, and
 * not the pack it points at: two instances may legitimately want the same folder name, and a UUID needs no
 * uniqueness check when one is created. The record names its folder and holds no path, since the data folder can
 * move under it: [folderIn] answers where the files are.
 */
@Serializable
data class PackInstance(
    /** UUID-as-string, generated at create time via `UUID.randomUUID().toString()`. */
    val id: String,
    val packRef: PackReference,
    val displayName: String,
    /**
     * Name of the pack's own folder, see [folderIn]. Never carries a
     * separator or any path-traversal component.
     */
    val instanceDirName: String,
    val createdAtEpoch: Long,
    val lastPlayedEpochOrZero: Long = 0L,
    /** Total seconds spent in-game across all sessions; summed on each game exit. */
    val playtimeSeconds: Long = 0L,
    /**
     * The build this instance is on, as its source labels builds. Null means it follows whatever its source
     * calls latest. See [followLatest], which says whether it may move on its own.
     */
    val pinnedPackVersion: String? = null,
    val runtime: InstanceRuntime = InstanceRuntime(),
    /**
     * Per-entry on/off toggles for the pack's optional content.
     * Entries the pack lists as required do not appear here (always
     * installed); the manifest is the source of truth for what's
     * required. Default empty = all-optional-off; the install flow
     * may pre-populate this from manifest defaults at create time.
     */
    val optionalContent: List<ContentToggle> = emptyList(),
    /**
     * Set when this instance was forked from another (Modrinth-style
     * "duplicate this pack and customise"). Tracks the source so the
     * UI can show "forked from X", and so future cross-source
     * import / sync flows have provenance to work with.
     */
    val forkedFrom: PackReference? = null,
    /** User-editable free text. Shown on the instance detail surface. */
    val notes: String = "",
    /**
     * Snapshot of the fields the launch command builder needs from the
     * mirror manifest (MC version, loader, Java major). Filled in by
     * the install / sync flow so Play does not require a fresh
     * manifest fetch. Null on instances created before the field
     * existed; the launch path falls back to a one-shot fetch in that
     * case, then writes the snapshot back.
     */
    val cachedManifest: CachedManifestSnapshot? = null,
    /**
     * Square pack icon, captured from the catalogue at install time. Drives the
     * Library card avatar; null (local imports, pre-field instances) falls back
     * to title initials.
     */
    val iconUrl: String? = null,
    /**
     * Wide banner, captured from the catalogue at install time. Backs the
     * Library card; null falls back to procedural pixel art.
     */
    val bannerUrl: String? = null,
    /**
     * The files the pack itself laid down when it was installed or last synced, which is the baseline an
     * update is measured against: a new build's manifest, this baseline and what is on disk together say what
     * to add, what to replace and what may safely go, and a file the person added is in none of the three and
     * is left alone. Recorded by whoever installs, from the hashes the source's manifest already carries. Null
     * on a record written before the field existed and on a pack of the person's own that no source installed.
     */
    val installedManifest: FileManifest? = null,
    /**
     * Whether this instance auto-updates to the mirror's latest build. True
     * (default) = follow latest; false = pinned, i.e. the user opted out of
     * auto-updates and stays on [pinnedPackVersion] until they update by hand.
     * Distinct from [pinnedPackVersion], which always records the CURRENT
     * installed version regardless of this policy.
     */
    val followLatest: Boolean = true,
    /**
     * Identity of the build this instance is on, as its source names builds --
     * [pinnedPackVersion] is the LABEL of that build and is not always unique.
     *
     * Modrinth publishes one version per loader and Minecraft version, and they
     * share a version number; three rows reading `1.15.56` are three different
     * builds. Asked by label, every one of them answers "this is the installed
     * one", and the surfaces that show which build is current, which to compare
     * against, and which a switch would move away from all agreed on the wrong
     * thing at once.
     *
     * Null on an instance installed before the field existed and on a source
     * whose labels are unique (the mirror numbers builds itself), where the
     * label is identity enough.
     */
    val installedBuildKey: String? = null,
) {
    /**
     * The label of the build this instance is on: [pinnedPackVersion], or the build it was installed from where
     * nothing was recorded since. Null means neither says, and the source's latest stands.
     */
    val installedVersion: String? get() = pinnedPackVersion ?: packRef.version

    /** Where this pack's files are, under the launcher's data folder [dataDir]. */
    fun folderIn(dataDir: Path): Path = InstanceFolders.of(dataDir, instanceDirName)
}
