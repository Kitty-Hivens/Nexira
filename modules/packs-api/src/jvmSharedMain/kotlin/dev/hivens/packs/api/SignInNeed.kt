package dev.hivens.packs.api

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/**
 * Who a pack needs the person signed in as before its game starts, carried on [CachedManifestSnapshot.authRequirement]:
 * with [provider], by its id in the launcher's registry.
 *
 * A pack that names nobody needs [LICENCE], whatever source it came from. A build that signs nobody in with the provider
 * starts the pack with no token.
 */
@Serializable(with = SignInNeedSerializer::class)
data class SignInNeed(val provider: String) {
    companion object {
        const val MICROSOFT: String = "microsoft"

        /** The player's own licence of the game. */
        val LICENCE: SignInNeed = SignInNeed(MICROSOFT)
    }
}

/**
 * Reads and writes the two needs there were before a need could name any provider the way they were written, so a record
 * made by either launcher is read by the other.
 */
internal object SignInNeedSerializer : KSerializer<SignInNeed> {
    private const val OF_SMARTYCRAFT = "hivens.core.data.PackAuthRequirement.SmartyCraft"
    private const val OF_MICROSOFT = "hivens.core.data.PackAuthRequirement.Microsoft"
    private val SMARTYCRAFT = SignInNeed("smartycraft")

    @OptIn(ExperimentalSerializationApi::class)
    @Serializable
    private class Written(
        @EncodeDefault(EncodeDefault.Mode.NEVER) val type: String? = null,
        /** Empty, and here for the launchers that read no need of SmartyCraft without it. */
        @EncodeDefault(EncodeDefault.Mode.NEVER) val serverId: String? = null,
        @EncodeDefault(EncodeDefault.Mode.NEVER) val provider: String? = null,
    )

    override val descriptor: SerialDescriptor = Written.serializer().descriptor

    override fun serialize(encoder: Encoder, value: SignInNeed) = encoder.encodeSerializableValue(
        Written.serializer(),
        when {
            value == SMARTYCRAFT -> Written(type = OF_SMARTYCRAFT, serverId = "")
            value == SignInNeed.LICENCE -> Written(type = OF_MICROSOFT)
            else -> Written(provider = value.provider)
        },
    )

    override fun deserialize(decoder: Decoder): SignInNeed {
        val written = decoder.decodeSerializableValue(Written.serializer())
        return when (written.type) {
            OF_SMARTYCRAFT -> SMARTYCRAFT
            OF_MICROSOFT -> SignInNeed.LICENCE
            else -> SignInNeed(written.provider ?: throw SerializationException("a sign-in need of '${written.type}' names no provider"))
        }
    }
}
