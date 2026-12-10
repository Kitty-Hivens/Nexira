package dev.hivens.loader.cleanroom

import dev.hivens.http.HttpClientProvider
import dev.hivens.launch.runtime.RuntimeProvisioner
import dev.hivens.launch.api.loader.LoaderChoice
import dev.hivens.launch.api.loader.LoaderResolver
import dev.hivens.launch.runtime.loader.LoaderRegistry
import dev.hivens.launch.runtime.loader.LoadersBrought
import dev.hivens.test.testTransferEngine
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteReadChannel
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.Comparator
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Cleanroom from its installer all the way to a launch-ready runtime: the loader resolves, and the launch merges
 * what it said onto the vanilla base and places it.
 *
 * The one test that joins the two, so it lives with the loader and stands the launcher's own provisioner up behind
 * it. What the loader alone answers is pinned by [CleanroomResolverTest], and how the merge treats a profile that
 * replaces the base is pinned by the launch's own.
 */
class CleanroomRuntimeTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val tmp: Path = Files.createTempDirectory("nexira-cleanroom-runtime")
    private val librariesDir: Path = tmp.resolve("libraries")
    private val assetsDir: Path = tmp.resolve("assets")

    @AfterTest
    fun cleanup() {
        if (!Files.exists(tmp)) return
        Files.walk(tmp).use { s -> s.sorted(Comparator.reverseOrder()).forEach { val _ = runCatching { Files.delete(it) } } }
    }

    private fun sha1(b: ByteArray) = MessageDigest.getInstance("SHA-1").digest(b).joinToString("") { "%02x".format(it) }

    private val clientBytes = "CLIENT".toByteArray()
    private val patchyBytes = "PATCHY".toByteArray()
    private val lwjgl2Bytes = "LWJGL2".toByteArray()
    private val crNormalBytes = "CR-NORMAL".toByteArray()
    private val crGlfwBytes = "CR-GLFW".toByteArray()
    private val crGlfwLinuxBytes = "CR-GLFW-LINUX".toByteArray()
    private val crGlfwWinBytes = "CR-GLFW-WIN".toByteArray()
    private val crCoreBytes = "CR-CORE".toByteArray()

    /**
     * A real-shaped Cleanroom installer jar: a self-contained `version.json` (Foundation main class, FML tweaker, a
     * normal lib, the LWJGL3 glfw base plus its linux and windows natives, and the core jar with an empty url) with
     * that core jar bundled under `maven/`. Mirrors the 0.6.x installer layout.
     */
    private val installer: ByteArray by lazy {
        val versionJson = """
            {"id":"1.12.2-Cleanroom-0.6.4",
             "mainClass":"top.outlands.foundation.boot.Foundation",
             "minecraftArguments":"--username player --tweakClass net.minecraftforge.fml.common.launcher.FMLTweaker --versionType Forge",
             "libraries":[
               {"name":"com.example:normal:1.0","downloads":{"artifact":{"path":"com/example/normal/1.0/normal-1.0.jar","url":"$CR_NORMAL_URL","sha1":"${sha1(crNormalBytes)}","size":${crNormalBytes.size}}}},
               {"name":"org.lwjgl:lwjgl-glfw:3.4.1","downloads":{"artifact":{"path":"org/lwjgl/lwjgl-glfw/3.4.1/lwjgl-glfw-3.4.1.jar","url":"$CR_GLFW_URL","sha1":"${sha1(crGlfwBytes)}","size":${crGlfwBytes.size}}}},
               {"name":"org.lwjgl:lwjgl-glfw:3.4.1:natives-linux","downloads":{"artifact":{"path":"org/lwjgl/lwjgl-glfw/3.4.1/lwjgl-glfw-3.4.1-natives-linux.jar","url":"$CR_GLFW_LINUX_URL","sha1":"${sha1(crGlfwLinuxBytes)}","size":${crGlfwLinuxBytes.size}}}},
               {"name":"org.lwjgl:lwjgl-glfw:3.4.1:natives-windows","downloads":{"artifact":{"path":"org/lwjgl/lwjgl-glfw/3.4.1/lwjgl-glfw-3.4.1-natives-windows.jar","url":"$CR_GLFW_WIN_URL","sha1":"${sha1(crGlfwWinBytes)}","size":${crGlfwWinBytes.size}}}},
               {"name":"com.cleanroommc:cleanroom:0.6.4","downloads":{"artifact":{"path":"com/cleanroommc/cleanroom/0.6.4/cleanroom-0.6.4.jar","url":"","sha1":"${sha1(crCoreBytes)}","size":${crCoreBytes.size}}}}
             ]}
        """.trimIndent()
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("version.json")); zip.write(versionJson.toByteArray()); zip.closeEntry()
            zip.putNextEntry(ZipEntry("maven/com/cleanroommc/cleanroom/0.6.4/cleanroom-0.6.4.jar")); zip.write(crCoreBytes); zip.closeEntry()
        }
        out.toByteArray()
    }

    /**
     * A vanilla 1.12.2-shaped base that carries LWJGL2 (the `org.lwjgl.lwjgl` group) beside patchy, so the swap
     * across groups can be observed, and serves the Cleanroom installer and its libraries beside it.
     */
    private fun engine() = MockEngine { req ->
        val emptyIndex = """{"objects":{}}"""
        val versionJson = """
            {"assetIndex":{"id":"1.12","sha1":"${sha1(emptyIndex.toByteArray())}","size":${emptyIndex.length},"url":"$INDEX_URL"},
             "downloads":{"client":{"sha1":"${sha1(clientBytes)}","size":${clientBytes.size},"url":"$CLIENT_URL"}},
             "libraries":[
               {"name":"com.mojang:patchy:1.1","downloads":{"artifact":{"path":"com/mojang/patchy/1.1/patchy-1.1.jar","sha1":"${sha1(patchyBytes)}","size":${patchyBytes.size},"url":"$LIB_URL"}}},
               {"name":"org.lwjgl.lwjgl:lwjgl:2.9.4","downloads":{"artifact":{"path":"org/lwjgl/lwjgl/lwjgl/2.9.4/lwjgl-2.9.4.jar","sha1":"${sha1(lwjgl2Bytes)}","size":${lwjgl2Bytes.size},"url":"$LWJGL2_URL"}}}
             ]}
        """.trimIndent()
        when (val url = req.url.toString()) {
            MANIFEST_URL -> respond("""{"versions":[{"id":"1.12.2","url":"$VERSION_URL"}]}""", HttpStatusCode.OK, jsonH)
            VERSION_URL -> respond(versionJson, HttpStatusCode.OK, jsonH)
            INDEX_URL -> respond(emptyIndex, HttpStatusCode.OK, jsonH)
            LIB_URL -> respond(ByteReadChannel(patchyBytes), HttpStatusCode.OK)
            CLIENT_URL -> respond(ByteReadChannel(clientBytes), HttpStatusCode.OK)
            LWJGL2_URL -> respond(ByteReadChannel(lwjgl2Bytes), HttpStatusCode.OK)
            CR_INSTALLER_URL -> respond(ByteReadChannel(installer), HttpStatusCode.OK)
            CR_NORMAL_URL -> respond(ByteReadChannel(crNormalBytes), HttpStatusCode.OK)
            CR_GLFW_URL -> respond(ByteReadChannel(crGlfwBytes), HttpStatusCode.OK)
            CR_GLFW_LINUX_URL -> respond(ByteReadChannel(crGlfwLinuxBytes), HttpStatusCode.OK)
            CR_GLFW_WIN_URL -> respond(ByteReadChannel(crGlfwWinBytes), HttpStatusCode.OK)
            else -> respond("missing $url", HttpStatusCode.NotFound)
        }
    }

    @Test
    fun `the runtime swaps LWJGL2 for LWJGL3 and keeps only this host's natives`() = runTest {
        val resolver = CleanroomResolver(testSetup(engine(), json), releaseBase = "https://cr.invalid/dl")
        val provider = HttpClientProvider { HttpClient(engine()) }
        val provisioner = RuntimeProvisioner(
            librariesDir = librariesDir,
            assetsDir = assetsDir,
            clientProvider = provider,
            transfers = testTransferEngine(provider),
            json = json,
            loaderRegistry = LoaderRegistry(resolverOnly(resolver)),
            osName = "Linux",
            osArch = "amd64",
            versionManifestUrl = MANIFEST_URL,
            resourcesBaseUrl = RES_BASE,
        )

        val rt = provisioner.ensureRuntime("1.12.2", "cleanroom", "0.6.4")

        assertEquals("top.outlands.foundation.boot.Foundation", rt.mainClass)
        assertEquals(25, rt.javaMajor)
        assertEquals(listOf("--tweakClass", "net.minecraftforge.fml.common.launcher.FMLTweaker"), rt.gameArgs)

        // Self-contained: the classpath is the overlay only. The vanilla libraries, LWJGL2 and the unrelated
        // patchy alike, are dropped; the loader's LWJGL3 base and its bundled core are there; no natives on -cp.
        assertTrue(rt.libraries.none { it.coord.group == "org.lwjgl.lwjgl" }, "vanilla LWJGL2 dropped")
        assertTrue(rt.libraries.none { it.coord.groupArtifact == "com.mojang:patchy" }, "vanilla libs dropped wholesale")
        assertTrue(rt.libraries.any { it.coord.groupArtifact == "org.lwjgl:lwjgl-glfw" && it.coord.classifier == null }, "LWJGL3 base present")
        assertTrue(rt.libraries.any { it.coord.groupArtifact == "com.cleanroommc:cleanroom" }, "bundled core provisioned onto -cp")
        assertTrue(rt.libraries.none { (it.coord.classifier ?: "").startsWith("natives") }, "no natives leaked onto -cp")

        // The native override is host-filtered: linux kept, windows dropped, the host being Linux.
        assertEquals(1, rt.natives.size, "only the host native, got ${rt.natives}")
        assertTrue(rt.natives.single().fileName.toString().contains("natives-linux"))

        // The bundled core landed with its real bytes.
        assertEquals("CR-CORE", librariesDir.resolve("com/cleanroommc/cleanroom/0.6.4/cleanroom-0.6.4.jar").toFile().readText())
    }

    private companion object {
        const val MANIFEST_URL = "https://t.invalid/manifest.json"
        const val VERSION_URL = "https://t.invalid/1.12.2.json"
        const val INDEX_URL = "https://t.invalid/1.12.json"
        const val LIB_URL = "https://t.invalid/patchy.jar"
        const val CLIENT_URL = "https://t.invalid/client.jar"
        const val LWJGL2_URL = "https://t.invalid/lwjgl2.jar"
        const val CR_INSTALLER_URL = "https://cr.invalid/dl/0.6.4/cleanroom-0.6.4-installer.jar"
        const val CR_NORMAL_URL = "https://cr.invalid/normal.jar"
        const val CR_GLFW_URL = "https://cr.invalid/glfw.jar"
        const val CR_GLFW_LINUX_URL = "https://cr.invalid/glfw-linux.jar"
        const val CR_GLFW_WIN_URL = "https://cr.invalid/glfw-win.jar"
        const val RES_BASE = "https://res.invalid"
        val jsonH = headersOf("Content-Type", "application/json")
    }
}

/** What the launch is handed when the only loader that matters is the one under test. */
private fun resolverOnly(resolver: LoaderResolver): LoadersBrought = object : LoadersBrought {
    override fun resolver(loader: String, mcVersion: String): LoaderResolver = resolver

    override fun choices(mcVersion: String): List<LoaderChoice> = emptyList()
}
