package dev.hivens.core.update.release

import kotlinx.serialization.Serializable
import java.security.KeyFactory
import java.security.PrivateKey
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/**
 * A key a release index may be signed with: its [id], which a signature names, and the public half as the base64 of its
 * X.509 SubjectPublicKeyInfo, an EC key on P-256. Several may be trusted at once, so a key is replaced by publishing
 * with the new one while the old is still trusted.
 */
class TrustedKey(val id: String, publicKeyBase64: String) {
    val key: PublicKey = KeyFactory.getInstance(KEY_ALGORITHM).generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(publicKeyBase64)))
}

/** What a release index is signed with: the [keyId] of the key, and the [signature] over the index's exact bytes, base64. */
@Serializable
data class IndexSignature(val keyId: String, val signature: String)

/**
 * Opens a release index only where its signature checks against a trusted key, since what it names is run: the launcher
 * lives in the data directory, outside anything the system checks, so the index's signature is the one check there is.
 * SHA-256 with ECDSA on P-256, which every JDK and Android from 31 have.
 *
 * The signature is over the index's exact bytes, so the index is checked before it is parsed and nothing of an unsigned
 * one is read.
 */
object SignedIndex {

    /** What opening an index came to. */
    sealed interface Opened {
        data class Valid(val index: ReleaseIndex) : Opened

        /** The index is not used, for [reason]. */
        data class Refused(val reason: String) : Opened
    }

    /**
     * The index [index] if [signature] is a valid signature of its bytes by one of [trusted], it parses, it holds
     * nothing a set could not be made from ([fault]) and it is for [platform].
     */
    fun open(index: ByteArray, signature: ByteArray, trusted: List<TrustedKey>, platform: String): Opened {
        val named = runCatching { ReleaseIndex.json.decodeFromString(IndexSignature.serializer(), signature.decodeToString()) }
            .getOrElse { return Opened.Refused("the signature cannot be read: ${it.message}") }
        val key = trusted.firstOrNull { it.id == named.keyId } ?: return Opened.Refused("the index is signed with '${named.keyId}', which is not trusted")
        val bytes = runCatching { Base64.getDecoder().decode(named.signature) }.getOrElse { return Opened.Refused("the signature is not base64") }
        val valid = runCatching {
            Signature.getInstance(SIGNATURE_ALGORITHM).run {
                initVerify(key.key)
                update(index)
                verify(bytes)
            }
        }.getOrDefault(false)
        if (!valid) return Opened.Refused("the signature does not match the index")
        val parsed = runCatching { ReleaseIndex.json.decodeFromString(ReleaseIndex.serializer(), index.decodeToString()) }
            .getOrElse { return Opened.Refused("the index cannot be read: ${it.message}") }
        parsed.fault()?.let { return Opened.Refused(it) }
        if (parsed.platform != platform) return Opened.Refused("the index is for ${parsed.platform}, not $platform")
        return Opened.Valid(parsed)
    }

    /** The signature of [index] by [key], named [keyId], as [open] reads it. For the release build and for tests. */
    fun sign(index: ByteArray, keyId: String, key: PrivateKey): ByteArray {
        val signed = Signature.getInstance(SIGNATURE_ALGORITHM).run {
            initSign(key)
            update(index)
            sign()
        }
        val signature = IndexSignature(keyId, Base64.getEncoder().encodeToString(signed))
        return ReleaseIndex.json.encodeToString(IndexSignature.serializer(), signature).encodeToByteArray()
    }
}

/** The algorithm of the keys release indexes are signed with. */
const val KEY_ALGORITHM: String = "EC"

/** How a release index is signed. */
const val SIGNATURE_ALGORITHM: String = "SHA256withECDSA"
