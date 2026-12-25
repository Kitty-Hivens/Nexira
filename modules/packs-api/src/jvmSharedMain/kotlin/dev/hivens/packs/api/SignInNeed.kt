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
 * with [provider], by its id in the launcher's registry, and for [server] of that provider where the pack joins one.
 *
 * A pack that names nobody needs [LICENCE], whatever source it came from. A build that signs nobody in with the provider
 * starts the pack with no token.
 */
@Serializable(with = SignInNeedSerializer::class)
data class SignInNeed(val provider: String, val server: String? = null) {
    companion object {
        const val MICROSOFT: String = "microsoft"
        const val SMARTYCRAFT: String = "smartycraft"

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

    @OptIn(ExperimentalSerializationApi::class)
    @Serializable
    private class Written(
        @EncodeDefault(EncodeDefault.Mode.NEVER) val type: String? = null,
        @EncodeDefault(EncodeDefault.Mode.NEVER) val serverId: String? = null,
        @EncodeDefault(EncodeDefault.Mode.NEVER) val provider: String? = null,
        @EncodeDefault(EncodeDefault.Mode.NEVER) val server: String? = null,
    )

    override val descriptor: SerialDescriptor = Written.serializer().descriptor

    override fun serialize(encoder: Encoder, value: SignInNeed) = encoder.encodeSerializableValue(
        Written.serializer(),
        when {
            value.provider == SignInNeed.SMARTYCRAFT && value.server != null -> Written(type = OF_SMARTYCRAFT, serverId = value.server)
            value == SignInNeed.LICENCE -> Written(type = OF_MICROSOFT)
            else -> Written(provider = value.provider, server = value.server)
        },
    )

    override fun deserialize(decoder: Decoder): SignInNeed {
        val written = decoder.decodeSerializableValue(Written.serializer())
        return when (written.type) {
            OF_SMARTYCRAFT -> SignInNeed(SignInNeed.SMARTYCRAFT, written.serverId)
            OF_MICROSOFT -> SignInNeed.LICENCE
            else -> SignInNeed(written.provider ?: throw SerializationException("a sign-in need of '${written.type}' names no provider"), written.server)
        }
    }
}
