package dev.hivens.update.sets

import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** A release index is used only when a trusted key signed its exact bytes and it names nothing a set could not be made from. */
class SignedIndexTest {

    private fun keyPair(): KeyPair = KeyPairGenerator.getInstance(KEY_ALGORITHM).apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()

    private val release = keyPair()
    private val trusted = listOf(TrustedKey("release-1", Base64.getEncoder().encodeToString(release.public.encoded)))

    private val sha = "a".repeat(64)

    private fun index(
        layers: List<Layer> = listOf(Layer("app", "app-2.5.0.tar", 10, sha, mapOf("lib/nexira.jar" to LayerFile(10, sha)))),
        platform: String = "linux-x64",
    ) = ReleaseIndex(version = "2.5.0", platform = platform, layers = layers)

    private fun bytes(index: ReleaseIndex) = ReleaseIndex.json.encodeToString(ReleaseIndex.serializer(), index).encodeToByteArray()

    private fun open(bytes: ByteArray, signature: ByteArray = SignedIndex.sign(bytes, "release-1", release.private)) =
        SignedIndex.open(bytes, signature, trusted, "linux-x64")

    @Test
    fun `an index signed by a trusted key opens`() {
        val opened = assertIs<SignedIndex.Opened.Valid>(open(bytes(index())))
        assertEquals("2.5.0", opened.index.version)
    }

    @Test
    fun `an index that still lists patches, as releases up to 2_5_2 do, opens`() {
        val old = bytes(index()).decodeToString().dropLast(1) + ""","patches":[]}"""
        assertIs<SignedIndex.Opened.Valid>(open(old.encodeToByteArray()))
    }

    @Test
    fun `a byte changed after signing refuses the whole index`() {
        val good = bytes(index())
        val signature = SignedIndex.sign(good, "release-1", release.private)
        val tampered = good.decodeToString().replace("app-2.5.0.tar", "app-2.5.1.tar").encodeToByteArray()
        assertIs<SignedIndex.Opened.Refused>(open(tampered, signature))
    }

    @Test
    fun `a key nobody trusts is refused, even with a valid signature of its own`() {
        val stranger = keyPair()
        val b = bytes(index())
        val refused = assertIs<SignedIndex.Opened.Refused>(open(b, SignedIndex.sign(b, "release-1", stranger.private)))
        assertTrue("does not match" in refused.reason, refused.reason)
        assertIs<SignedIndex.Opened.Refused>(open(b, SignedIndex.sign(b, "someone", stranger.private)))
    }

    @Test
    fun `an index for another platform is refused`() {
        assertIs<SignedIndex.Opened.Refused>(open(bytes(index(platform = "windows-x64"))))
    }

    @Test
    fun `a path that would leave the set refuses the index`() {
        listOf("../evil", "/etc/passwd", "lib/../../x", "lib\\x", "lib//x", "").forEach { path ->
            val evil = index(layers = listOf(Layer("app", "app.tar", 1, sha, mapOf(path to LayerFile(1, sha)))))
            assertIs<SignedIndex.Opened.Refused>(open(bytes(evil)), "'$path' was let through")
        }
    }

    @Test
    fun `an asset name that is a path refuses the index`() {
        val evil = index(layers = listOf(Layer("app", "../app.tar", 1, sha, emptyMap())))
        assertIs<SignedIndex.Opened.Refused>(open(bytes(evil)))
    }

    @Test
    fun `a file in two layers and a layer named twice refuse the index`() {
        val file = mapOf("lib/a.jar" to LayerFile(1, sha))
        assertIs<SignedIndex.Opened.Refused>(open(bytes(index(layers = listOf(Layer("app", "a.tar", 1, sha, file), Layer("libraries", "l.tar", 1, sha, file))))))
        assertIs<SignedIndex.Opened.Refused>(open(bytes(index(layers = listOf(Layer("app", "a.tar", 1, sha, emptyMap()), Layer("app", "b.tar", 1, sha, emptyMap()))))))
    }

    @Test
    fun `a layer packed in a way this launcher does not read refuses the index`() {
        val layer = Layer("runtime", "runtime.layer.xz", 10, sha, mapOf("lib/modules" to LayerFile(10, sha)), packed = Packed("xz", 4, sha))
        val refused = assertIs<SignedIndex.Opened.Refused>(open(bytes(index(layers = listOf(layer)))))
        assertTrue("xz" in refused.reason, refused.reason)
        assertIs<SignedIndex.Opened.Valid>(open(bytes(index(layers = listOf(layer.copy(packed = Packed(Packed.GZIP, 4, sha)))))))
    }

    @Test
    fun `an index of a newer shape is refused rather than half read`() {
        assertIs<SignedIndex.Opened.Refused>(open(bytes(index().copy(schema = ReleaseIndex.SCHEMA + 1))))
    }
}
