package dev.hivens.source.mirror.wire

import dev.hivens.catalogue.api.VersionChannel
import dev.hivens.packs.api.PackBuild
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.nullable
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Wire shape of `GET /v1/packs/{id}/manifest/versions`: the per-build listing
 * the mirror retains for a pack, newest first by publish date. The server order
 * is canonical -- release and SNAPSHOT builds interleave, and version-tuple
 * sorting misorders them (only the timestamps rank across channels). [latest]
 * names the build the bare manifest endpoint serves.
 */
@Serializable
data class SmrtManifestVersions(
    val latest: String? = null,
    val builds: List<SmrtBuild> = emptyList(),
) {
    /** [builds] as any source's builds read, with the one [latest] names marked, their notes in the reader's languages [tags]. */
    fun toPackBuilds(tags: List<String> = emptyList()): List<PackBuild> =
        builds.map { it.toPackBuild(tags).copy(servedAsLatest = it.versionNumber == latest) }
}

/**
 * One build in the mirror's listing, as the wire names its fields. The cached
 * copy of a listing is written back in the same shape.
 *
 * [fingerprint] is absent on builds that predate it. [modsCount] and
 * [assetsCount] are null where the mirror does not say, which is not zero.
 */
@Serializable
data class SmrtBuild(
    @SerialName("version_number") val versionNumber: String,
    @SerialName("version_type") val versionType: String? = null,
    @SerialName("date_published") val datePublished: String? = null,
    val fingerprint: String? = null,
    /** Curator-authored release notes for this build (CommonMark); absent when none were given. */
    val changelog: String? = null,
    /** [changelog] by language tag, picked by [forLanguage]. */
    @SerialName("changelog_i18n") val changelogI18n: Map<String, String>? = null,
    @SerialName("mods_count") val modsCount: Int? = null,
    @SerialName("assets_count") val assetsCount: Int? = null,
    @SerialName("minecraft_version") val minecraftVersion: String? = null,
    /** The listing carries `{name, version}`; only the name is read. */
    @SerialName("loader")
    @Serializable(with = LoaderNameSerializer::class)
    val loaderName: String? = null,
    @SerialName("size_bytes") val sizeBytes: Long? = null,
) {
    /** Channel of this build, derived from the version string when the field is absent or unknown. */
    val channel: VersionChannel get() = VersionChannel.of(versionType, versionNumber)

    /** This build with its release notes in the first of the reader's languages [tags] the curator wrote them in. */
    fun forLanguage(tags: List<String>): SmrtBuild =
        if (changelogI18n == null) this else copy(changelog = inLanguage(changelog, changelogI18n, tags))

    /** The build as any source's build reads, its notes in the reader's languages [tags]. A mirror label is its identity. */
    fun toPackBuild(tags: List<String> = emptyList()): PackBuild = forLanguage(tags).let { b ->
        PackBuild(
            versionNumber = b.versionNumber,
            versionType = b.versionType,
            datePublished = b.datePublished,
            fingerprint = b.fingerprint,
            changelog = b.changelog,
            modsCount = b.modsCount,
            assetsCount = b.assetsCount,
            minecraftVersion = b.minecraftVersion,
            loaderName = b.loaderName,
            sizeBytes = b.sizeBytes,
        )
    }
}

/**
 * A build's loader as its name, from either shape it comes in.
 *
 * The mirror's listing writes `{"name": "neoforge", "version": "21.1.200"}`, and
 * the copy this client keeps on disk writes back the bare name. Both decode to the
 * name, and anything else to null rather than failing the listing over one field.
 */
@OptIn(ExperimentalSerializationApi::class)
internal object LoaderNameSerializer : KSerializer<String?> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("PackBuildLoader", PrimitiveKind.STRING).nullable

    override fun deserialize(decoder: Decoder): String? {
        val json = decoder as? JsonDecoder ?: return decoder.decodeString()
        return when (val element = json.decodeJsonElement()) {
            is JsonObject -> (element["name"] as? JsonPrimitive)?.contentOrNull
            is JsonPrimitive -> element.contentOrNull
            else -> null
        }?.takeIf { it.isNotBlank() }
    }

    override fun serialize(encoder: Encoder, value: String?) {
        if (value == null) encoder.encodeNull() else encoder.encodeString(value)
    }
}
