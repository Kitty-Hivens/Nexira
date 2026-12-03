package dev.hivens.core.update.release

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * What one release of the launcher is made of on one platform: its layers, each an uncompressed archive published as
 * one asset, the files each unpacks to, and the patches that turn the layers of the release before into these.
 *
 * The launcher itself lives in the data directory and the shipped artifact only starts it, so an update is a new set
 * assembled beside the running one from what this index names. A layer whose [Layer.sha256] the running set already has
 * is not fetched at all, which is the usual case for the runtime and the libraries: what changes from release to release
 * is the launcher's own code, which is small. A layer that changed comes as a [LayerPatch] where one fits the layer held,
 * and whole otherwise.
 *
 * Read only through [SignedIndex.open], which refuses an index whose signature does not check: what it names is run.
 */
@Serializable
data class ReleaseIndex(
    /** The shape of this document. A launcher refuses one newer than it reads. */
    val schema: Int = SCHEMA,
    /** The launcher's version this release is, plain semver with an optional pre-release part. */
    val version: String,
    /** The platform the layers are built for, `linux-x64`, `windows-x64`, `macos-arm64`, `android-arm64` and so on. */
    val platform: String,
    /** The layers, in the order they are unpacked. Each id once. */
    val layers: List<Layer>,
    /** Patches from the layers of the release before this one. Absent where nothing earlier is patched from. */
    val patches: List<LayerPatch> = emptyList(),
) {
    companion object {
        /** The shape this launcher writes and reads. */
        const val SCHEMA: Int = 1

        internal val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    }
}

/**
 * One layer of a release: the runtime, the libraries, the launcher's own code, the modules it ships. Its archive is
 * [size] bytes whose SHA-256 is [sha256], published as the asset [asset], packed where [packed] says so, and unpacked
 * into [files].
 *
 * The archive is the contents of [files] one after another, in the order of their paths, and nothing else (see
 * [LayerBlob]). So a set that holds the layer holds its archive too, made again from its files whenever it is needed,
 * which is what a patch to the next release is applied to, and no copy of it is kept on disk. Its [sha256] is what the
 * layer is: two releases whose layer has the same one have the same files, however each was published.
 */
@Serializable
data class Layer(
    /** What the layer is, `runtime`, `libraries`, `app`, `modules`. A set holds each id once. */
    val id: String,
    /** The release asset holding the layer, by its name within the release. */
    val asset: String,
    /** The size of the archive. */
    val size: Long,
    /** The SHA-256 of the archive. */
    val sha256: String,
    /** Every file the layer unpacks to, by its path within the set. */
    val files: Map<String, LayerFile>,
    /** How [asset] is packed, where it is not the archive as it is. */
    val packed: Packed? = null,
) {
    /** The size of [asset] as it is fetched. */
    val assetSize: Long get() = packed?.size ?: size

    /** The SHA-256 of [asset] as it is fetched. */
    val assetSha256: String get() = packed?.sha256 ?: sha256
}

/**
 * A layer's asset packed as [encoding], [size] bytes whose SHA-256 is [sha256]. Only `gzip` is read. A layer is packed
 * where that saves enough to be worth it, which is the runtime: its class image is stored as it is and packs to a
 * third, while jars are compressed already.
 */
@Serializable
data class Packed(
    val encoding: String,
    val size: Long,
    val sha256: String,
) {
    companion object {
        /** gzip, RFC 1952, which every JVM and Android reads without a library. */
        const val GZIP: String = "gzip"
    }
}

/** One file a layer unpacks to: its size and SHA-256, which the unpacked file is checked against, and whether it is run. */
@Serializable
data class LayerFile(
    val size: Long,
    val sha256: String,
    /** Whether the file is made executable where it is unpacked: the runtime's `java`, its native libraries. */
    val executable: Boolean = false,
)

/**
 * A patch that turns the layer [layer] whose archive is [fromSha256] into the archive of this release's layer of that id,
 * published as the asset [asset] of [size] bytes and SHA-256 [sha256]. Made with zstd's `--patch-from` the old archive.
 * The archive it produces is checked against the layer's own [Layer.sha256] before anything of it is used.
 */
@Serializable
data class LayerPatch(
    val layer: String,
    val fromSha256: String,
    val asset: String,
    val size: Long,
    val sha256: String,
)

/** This index as the bytes a release publishes and signs, for the release build and for tests. */
fun ReleaseIndex.encode(): ByteArray = ReleaseIndex.json.encodeToString(ReleaseIndex.serializer(), this).encodeToByteArray()

/** Why a [ReleaseIndex] cannot be used as it is, or null where it can. */
fun ReleaseIndex.fault(): String? {
    if (schema > ReleaseIndex.SCHEMA) return "the index is of schema $schema, newer than ${ReleaseIndex.SCHEMA}"
    if (!VERSION.matches(version)) return "'$version' is no version"
    if (!NAME.matches(platform)) return "'$platform' is no platform"
    if (layers.isEmpty()) return "the release has no layers"
    val ids = HashSet<String>()
    val paths = HashMap<String, String>()
    for (layer in layers) {
        if (!NAME.matches(layer.id)) return "'${layer.id}' is no layer id"
        if (!ids.add(layer.id)) return "the layer '${layer.id}' is named twice"
        assetFault(layer.asset)?.let { return it }
        digestFault(layer.sha256)?.let { return "the layer '${layer.id}': $it" }
        if (layer.size < 0) return "the layer '${layer.id}' has a negative size"
        layer.packed?.let { packed ->
            if (packed.encoding != Packed.GZIP) return "the layer '${layer.id}' is packed as '${packed.encoding}', which this launcher does not read"
            digestFault(packed.sha256)?.let { return "the layer '${layer.id}': $it" }
            if (packed.size < 0) return "the layer '${layer.id}' has a negative packed size"
        }
        for ((path, file) in layer.files) {
            pathFault(path)?.let { return "the layer '${layer.id}': $it" }
            paths.put(path, layer.id)?.let { other -> return "'$path' is in both '$other' and '${layer.id}'" }
            digestFault(file.sha256)?.let { return "'$path': $it" }
            if (file.size < 0) return "'$path' has a negative size"
        }
    }
    for (patch in patches) {
        if (patch.layer !in ids) return "a patch is for the layer '${patch.layer}', which the release does not have"
        assetFault(patch.asset)?.let { return it }
        digestFault(patch.fromSha256)?.let { return "a patch of '${patch.layer}': $it" }
        digestFault(patch.sha256)?.let { return "a patch of '${patch.layer}': $it" }
        if (patch.size < 0) return "a patch of '${patch.layer}' has a negative size"
    }
    return null
}

private fun assetFault(asset: String): String? =
    if (ASSET.matches(asset)) null else "'$asset' is no asset name"

private fun digestFault(sha256: String): String? =
    if (SHA256.matches(sha256)) null else "'$sha256' is no SHA-256"

/**
 * Why [path] cannot name a file within a set: it must stay inside it, so no leading `/`, no `\`, no empty, `.` or `..`
 * part, nothing but plain names joined by `/`.
 */
private fun pathFault(path: String): String? {
    if (path.isEmpty() || path.startsWith("/") || '\\' in path) return "'$path' is no path within the set"
    if (path.split('/').any { it.isEmpty() || it == "." || it == ".." || !PART.matches(it) }) return "'$path' is no path within the set"
    return null
}

private val VERSION = Regex("""\d+\.\d+\.\d+(-[0-9A-Za-z.-]+)?""")
private val NAME = Regex("[a-z0-9][a-z0-9-]*")
private val ASSET = Regex("""[A-Za-z0-9][A-Za-z0-9._-]*""")
private val SHA256 = Regex("[0-9a-f]{64}")
private val PART = Regex("""[A-Za-z0-9._+@-]+""")
