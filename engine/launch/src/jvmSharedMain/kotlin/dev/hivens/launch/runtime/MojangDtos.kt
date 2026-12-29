package dev.hivens.launch.runtime

import dev.hivens.launch.api.loader.MojangJavaVersion
import dev.hivens.launch.api.loader.MojangArguments
import dev.hivens.launch.api.loader.MojangArtifact
import dev.hivens.launch.api.loader.MojangLibrary
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Minimal models of Mojang's official launcher-meta wire formats -- only
 * the fields the runtime provisioner consumes. The shared [kotlinx.serialization.json.Json]
 * is configured with `ignoreUnknownKeys = true`, so the dozens of fields
 * we omit (compliance level, native classifiers, ...) parse and are discarded.
 * The logging config is one of them, and [dev.hivens.launch.GameLogConfig] stands in its place.
 *
 * What a loader reads of the same format is in the launch API, since a loader's overlay is written in it too:
 * a library and the files behind it, the rules that pick one, and the modern argument block.
 */

// -- version_manifest_v2.json (piston-meta) --------------------------------

@Serializable
data class MojangVersionManifest(
    val versions: List<MojangVersionRef> = emptyList(),
)

@Serializable
data class MojangVersionRef(
    val id: String,
    val url: String,
)

// -- the per-version json (e.g. 1.12.2.json) -------------------------------

@Serializable
data class MojangVersion(
    val assetIndex: MojangAssetIndexRef,
    val downloads: MojangDownloads,
    val libraries: List<MojangLibrary> = emptyList(),
    /** What the game is started through. */
    val mainClass: String = RuntimeProvisioner.VANILLA_MAIN_CLASS,
    /** What a version up to 1.12.2 is called with, in one line. See [gameTemplate]. */
    val minecraftArguments: String? = null,
    /**
     * Modern-format launch args (1.13+). Null on legacy versions, which
     * instead carry a flat `minecraftArguments` string. A modern loader
     * overlay inheritsFrom this vanilla base, so the merged jvm args are
     * vanilla's (here) + the loader's.
     */
    val arguments: MojangArguments? = null,
    /**
     * Mojang's declared Java major (present 1.17+; absent on legacy versions
     * -> null, where the launcher falls back to its version heuristic).
     * Authoritative when present -- we should not guess what Mojang already states.
     */
    val javaVersion: MojangJavaVersion? = null,
) {
    /**
     * [minecraftArguments] word by word, for a version that takes its session in one piece, and empty for every other.
     *
     * Those are 1.6.4 and older, and they differ among themselves: the name and the session stand first with no key up to
     * 1.5.2, and a snapshot may take its folder as `--workDir`. What came after them is called the same way throughout, and
     * [dev.hivens.launch.GameCommandBuilder] has that call written out.
     */
    val gameTemplate: List<String>
        get() = minecraftArguments.orEmpty().split(' ').takeIf { SESSION in it }.orEmpty()

    companion object {
        /** The session in one piece, `token:<access token>:<uuid>`. */
        const val SESSION = $$"${auth_session}"
    }
}

@Serializable
data class MojangAssetIndexRef(
    val id: String,
    val sha1: String,
    val size: Long = 0,
    val totalSize: Long = 0,
    val url: String,
)

@Serializable
data class MojangDownloads(
    val client: MojangArtifact,
)

// -- the asset index (e.g. 1.12.json) --------------------------------------

@Serializable
data class MojangAssetIndex(
    val objects: Map<String, MojangAssetObject> = emptyMap(),
    /** Whether the game reads the files by name from a folder of their own, as 1.6 to 1.7.2 do. */
    val virtual: Boolean = false,
    /** Whether it reads them by name from `resources/` in its own folder, as 1.5.2 and older do. */
    @SerialName("map_to_resources") val mapToResources: Boolean = false,
)

@Serializable
data class MojangAssetObject(
    val hash: String,
    val size: Long = 0,
)
