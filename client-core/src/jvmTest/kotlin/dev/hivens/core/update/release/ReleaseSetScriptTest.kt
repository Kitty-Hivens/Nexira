package dev.hivens.core.update.release

import org.junit.jupiter.api.Assumptions.assumeTrue
import java.nio.file.Files
import java.nio.file.Path
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import java.util.concurrent.TimeUnit
import kotlin.io.path.createTempDirectory
import kotlin.io.path.readBytes
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * The release build's `scripts/make-release-set.py` against the launcher's own reader: the layers it cuts, the index it
 * writes and the signature openssl makes from the release key are what [SignedIndex] and [LayerBlob] accept, so a
 * release is not first found unreadable by a launcher that already took it.
 */
class ReleaseSetScriptTest {

    private val dir: Path = createTempDirectory("release-set")
    private val script: String? = System.getProperty("nexira.test.releaseSetScript")
    private val python: String? = listOf("python3", "python").firstOrNull { runs(it, "--version") }
    private val windows = System.getProperty("os.name").startsWith("Windows")

    @AfterTest
    fun cleanUp() {
        val _ = dir.toFile().deleteRecursively()
    }

    private fun runs(vararg command: String): Boolean = runCatching {
        val process = ProcessBuilder(*command).redirectErrorStream(true).start()
        process.inputStream.readAllBytes()
        process.waitFor(30, TimeUnit.SECONDS) && process.exitValue() == 0
    }.getOrDefault(false)

    private fun script(vararg args: String, env: Map<String, String> = emptyMap()): String {
        val process = ProcessBuilder(listOf(python!!, script!!) + args).redirectErrorStream(true).apply { environment().putAll(env) }.start()
        val output = process.inputStream.readAllBytes().decodeToString()
        assertTrue(process.waitFor(60, TimeUnit.SECONDS), "the script did not finish")
        assertEquals(0, process.exitValue(), output)
        return output
    }

    /** A set laid out the way `:legacy-app:releaseSet` lays it out. */
    private fun laidOutSet(): Path {
        val set = dir.resolve("set")
        val files = set.resolve("files")
        mapOf(
            "runtime/bin/java" to "#!/bin/sh\n",
            "runtime/lib/modules" to "modules ".repeat(1000),
            "runtime/release" to "JAVA_VERSION=\"27\"\n",
            "lib/legacy-app-desktop.jar" to "ui",
            "lib/kotlin-stdlib-2.3.0.jar" to "stdlib",
            "lib/okio-jvm-3.9.0.jar" to "okio",
            "classpath" to "lib/legacy-app-desktop.jar\nlib/kotlin-stdlib-2.3.0.jar\nlib/okio-jvm-3.9.0.jar\n",
            "launch.args" to "-Xmx512m\n",
        ).forEach { (path, text) ->
            val file = files.resolve(path)
            Files.createDirectories(file.parent)
            file.writeText(text)
        }
        if (!windows) files.resolve("runtime/bin/java").toFile().setExecutable(true)
        set.resolve("layers.json").writeText(
            """{"runtime": ["runtime"], "libraries": ["lib/kotlin-stdlib-2.3.0.jar", "lib/okio-jvm-3.9.0.jar"], "app": ["lib/legacy-app-desktop.jar", "classpath", "launch.args"]}""",
        )
        return set
    }

    @Test
    fun `a set cut by the script, signed by openssl, opens and unpacks to the files it was cut from`() {
        assumeTrue(script != null && python != null, "python is not on PATH")
        assumeTrue(runs("openssl", "version"), "openssl is not on PATH")

        val set = laidOutSet()
        val out = dir.resolve("out")
        script("layers", "--set", set.toString(), "--version", "2.5.0-nightly.20261201", "--platform", "linux-x64", "--out", out.toString())

        val keys = KeyPairGenerator.getInstance(KEY_ALGORITHM).apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val indexFile = out.resolve("release-index-linux-x64.json")
        script(
            "sign", "--key-id", "test", indexFile.toString(),
            env = mapOf("NEXIRA_RELEASE_KEY" to Base64.getEncoder().encodeToString(keys.private.encoded)),
        )

        val trusted = listOf(TrustedKey("test", Base64.getEncoder().encodeToString(keys.public.encoded)))
        val opened = SignedIndex.open(indexFile.readBytes(), out.resolve("release-index-linux-x64.json.sig").readBytes(), trusted, "linux-x64")
        val index = assertIs<SignedIndex.Opened.Valid>(opened).index

        assertEquals("2.5.0-nightly.20261201", index.version)
        assertEquals(listOf("runtime", "libraries", "app"), index.layers.map { it.id })
        assertEquals(
            setOf("lib/legacy-app-desktop.jar", "classpath", "launch.args"),
            index.layers.single { it.id == "app" }.files.keys,
        )
        assertEquals(Packed.GZIP, index.layers.single { it.id == "runtime" }.packed?.encoding, "the runtime packs well and is published packed")
        assertEquals(null, index.layers.single { it.id == "libraries" }.packed, "a layer that does not pack is published as it is")
        val java = index.layers.single { it.id == "runtime" }.files.getValue("runtime/bin/java")
        assertEquals(!windows, java.executable)

        val unpacked = dir.resolve("unpacked")
        for (layer in index.layers) {
            val asset = out.resolve(layer.asset)
            assertEquals(layer.assetSize, Files.size(asset))
            LayerBlob.open(layer, asset).use { LayerBlob.unpack(layer, it, unpacked) }
            assertEquals(layer.sha256, LayerBlob.sha256(layer, unpacked), "the archive made again from the unpacked files is the published one")
        }
        assertEquals(set.resolve("files/runtime/lib/modules").readText(), unpacked.resolve("runtime/lib/modules").readText())
    }

    @Test
    fun `an index signed by a key not trusted does not open`() {
        assumeTrue(script != null && python != null, "python is not on PATH")
        assumeTrue(runs("openssl", "version"), "openssl is not on PATH")

        val out = dir.resolve("out")
        script("layers", "--set", laidOutSet().toString(), "--version", "2.5.0", "--platform", "linux-x64", "--out", out.toString())
        val signer = KeyPairGenerator.getInstance(KEY_ALGORITHM).apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val other = KeyPairGenerator.getInstance(KEY_ALGORITHM).apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val indexFile = out.resolve("release-index-linux-x64.json")
        script("sign", "--key-id", "test", indexFile.toString(), env = mapOf("NEXIRA_RELEASE_KEY" to Base64.getEncoder().encodeToString(signer.private.encoded)))

        val trusted = listOf(TrustedKey("test", Base64.getEncoder().encodeToString(other.public.encoded)))
        val opened = SignedIndex.open(indexFile.readBytes(), out.resolve("release-index-linux-x64.json.sig").readBytes(), trusted, "linux-x64")
        assertIs<SignedIndex.Opened.Refused>(opened)
    }
}
