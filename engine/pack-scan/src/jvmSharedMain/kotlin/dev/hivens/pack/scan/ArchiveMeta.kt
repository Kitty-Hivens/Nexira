package dev.hivens.pack.scan

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.util.Base64

/** What an archive says of itself, as [ArchiveReader] reads it and [ContentScanCache] keeps it. */
@Serializable
data class ArchiveMeta(
    val name: String? = null,
    val version: String? = null,
    val description: String? = null,
    @Serializable(with = Base64Bytes::class)
    val icon: ByteArray? = null,
    val homepageUrl: String? = null,
    val license: String? = null,
    val authors: List<String> = emptyList(),
    val dependencies: List<String> = emptyList(),
    /** Every loader whose manifest the archive carries. */
    val loaders: List<String> = emptyList(),
    /**
     * The game versions the archive names, where it names any. Fabric and Quilt declare them as a dependency on
     * minecraft, which [dependencies] leaves out since it is no mod.
     */
    val gameVersions: List<String> = emptyList(),
    val provides: List<ProvidedMod> = emptyList(),
    val requires: List<ModRequirement> = emptyList(),
)

/**
 * Icon bytes as Base64 text instead of kotlinx's default number-per-byte JSON
 * array, which inflates a PNG 3-4x and is what pushed real entries past the
 * Xodus loggable limit. Pre-Base64 entries fail to decode, which reads as a
 * cache miss: the archive re-parses and the entry is rewritten in this format.
 */
internal object Base64Bytes : KSerializer<ByteArray> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("hivens.Base64Bytes", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: ByteArray) = encoder.encodeString(Base64.getEncoder().encodeToString(value))
    override fun deserialize(decoder: Decoder): ByteArray = Base64.getDecoder().decode(decoder.decodeString())
}
