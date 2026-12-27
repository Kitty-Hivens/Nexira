package dev.hivens.loader.liteloader

import dev.hivens.http.HttpClientProvider
import dev.hivens.launch.api.loader.LoaderSetup
import dev.hivens.launch.api.loader.LoaderVersionOption
import dev.hivens.launch.runtime.loader.ChannelLoaderFetch
import dev.hivens.launch.runtime.loader.KeptLoaderSources
import dev.hivens.launch.runtime.loader.LaunchLoaderSetup
import dev.hivens.test.testTransferEngine
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LiteLoaderResolverTest {

    private val json = Json { ignoreUnknownKeys = true }

    /** The shape of the live index, trimmed to three versions, its md5 deliberately not the file's. */
    private val index = """
        {"meta":{},"versions":{
          "1.12.2":{"repo":{"stream":"SNAPSHOT","type":"m2","url":"http://repo.test/snapshots/","classifier":""},
            "snapshots":{"com.mumfrey:liteloader":{
              "latest":{"version":"1.12.2-SNAPSHOT","file":"liteloader-1.12.2-SNAPSHOT.jar","md5":"1420785ecbfed5aff4a586c5c9dd97eb",
                "tweakClass":"com.mumfrey.liteloader.launch.LiteLoaderTweaker",
                "libraries":[{"name":"net.minecraft:launchwrapper:1.12"},{"name":"org.ow2.asm:asm-all:5.2"}]}}}},
          "1.7.10":{"repo":{"stream":"RELEASE","type":"ivy","url":"http://dl.test/versions/","classifier":"mcpnames"},
            "artefacts":{"com.mumfrey:liteloader":{
              "db7235ae":{"version":"1.7.10_00","file":"liteloader-1.7.10_00.jar","md5":"db7235aedb7235aedb7235aedb7235ae","tweakClass":"com.mumfrey.liteloader.launch.LiteLoaderTweaker",
                "libraries":[{"name":"net.minecraft:launchwrapper:1.11"}]},
              "63ada46e":{"version":"1.7.10_04","file":"liteloader-1.7.10_04.jar","md5":"63ada46e63ada46e63ada46e63ada46e","tweakClass":"com.mumfrey.liteloader.launch.LiteLoaderTweaker",
                "libraries":[{"name":"net.minecraft:launchwrapper:1.11"}]},
              "latest":{"version":"1.7.10_04","file":"liteloader-1.7.10.jar","md5":"63ada46e63ada46e63ada46e63ada46e","tweakClass":"com.mumfrey.liteloader.launch.LiteLoaderTweaker",
                "libraries":[{"name":"net.minecraft:launchwrapper:1.11"}]}}}},
          "1.5.2":{"repo":{"stream":"RELEASE","type":"ivy","url":"http://dl.test/versions/","classifier":"mcpnames"},
            "artefacts":{"com.mumfrey:liteloader":{
              "53639d52":{"version":"1.5.2_01","file":"liteloader-1.5.2_01.jar","md5":"53639d5253639d5253639d5253639d52","tweakClass":"com.mumfrey.liteloader.launch.LiteLoaderTweaker",
                "libraries":[{"name":"net.minecraft:launchwrapper:1.5"},{"name":"org.ow2.asm:asm-all:4.1"}]}}}}
        }}
    """.trimIndent()

    private val metadata = "<metadata><versioning><snapshot><timestamp>20171128.144431</timestamp><buildNumber>4</buildNumber></snapshot></versioning></metadata>"

    private fun engine(requested: MutableList<String>, online: () -> Boolean = { true }) = MockEngine { req ->
        val url = req.url.toString()
        requested += url
        if (!online()) return@MockEngine respond("offline", HttpStatusCode.ServiceUnavailable)
        when {
            url == "https://index.test/versions.json" -> respond(index, HttpStatusCode.OK)
            url.endsWith("/1.12.2-SNAPSHOT/maven-metadata.xml") -> respond(metadata, HttpStatusCode.OK)
            url.endsWith("liteloader-1.12.2-20171128.144431-4.jar.sha1") -> respond("e3197d8d8a4f60576bf9af88b654d2e94b8c56ea  liteloader.jar", HttpStatusCode.OK)
            url.endsWith(".sha1") && "launchwrapper" in url -> respond("1111111111111111111111111111111111111111", HttpStatusCode.OK)
            else -> respond("nope", HttpStatusCode.NotFound)
        }
    }

    /** What the launcher opens a loader with, over [engine] and keeping what it reads under [root]. */
    private fun setup(engine: HttpClientEngine, root: Path? = null): LoaderSetup {
        val provider = HttpClientProvider { HttpClient(engine) }
        return LaunchLoaderSetup(
            fetch = ChannelLoaderFetch(provider, testTransferEngine(provider)),
            keep = KeptLoaderSources(root, "liteloader"),
            json = json,
            installer = null,
        )
    }

    private fun resolver(requested: MutableList<String>, cacheDir: Path? = null, online: () -> Boolean = { true }) =
        LiteLoaderResolver(setup(engine(requested, online), cacheDir), "https://index.test/versions.json")

    @Test
    fun `it is offered for the versions of the game it has builds for`() {
        for (mc in listOf("1.12.2", "1.7.10", "1.5.2")) assertTrue(LiteLoaderLoader.serves(mc), mc)
        for (mc in listOf("1.13.2", "1.20.1", "1.8.3", "")) assertFalse(LiteLoaderLoader.serves(mc), mc)
    }

    @Test
    fun `a snapshot is fetched over https under its timestamped name and held to the published sha1`() = runTest {
        val requested = mutableListOf<String>()
        val profile = resolver(requested).resolve("1.12.2", "")

        assertEquals("1.12.2-SNAPSHOT", profile.version)
        assertEquals(LiteLoaderResolver.LAUNCHWRAPPER_MAIN, profile.mainClass)
        assertEquals(listOf("--tweakClass", "com.mumfrey.liteloader.launch.LiteLoaderTweaker"), profile.gameArgs)
        val jar = profile.libraries.first { it.coord.groupArtifact == "com.mumfrey:liteloader" }
        assertEquals("https://repo.test/snapshots/com/mumfrey/liteloader/1.12.2-SNAPSHOT/liteloader-1.12.2-20171128.144431-4.jar", jar.url)
        assertEquals("e3197d8d8a4f60576bf9af88b654d2e94b8c56ea", jar.sha1)
        assertTrue(requested.none { it.startsWith("http://") }, "every fetch is made over https: $requested")
    }

    @Test
    fun `its libraries come from where they are published`() = runTest {
        val profile = resolver(mutableListOf()).resolve("1.12.2", "")
        val wrapper = profile.libraries.first { it.coord.groupArtifact == "net.minecraft:launchwrapper" }
        assertEquals("https://libraries.minecraft.net/net/minecraft/launchwrapper/1.12/launchwrapper-1.12.jar", wrapper.url)
        assertEquals("1111111111111111111111111111111111111111", wrapper.sha1)
        val asm = profile.libraries.first { it.coord.groupArtifact == "org.ow2.asm:asm-all" }
        assertEquals("https://repo1.maven.org/maven2/org/ow2/asm/asm-all/5.2/asm-all-5.2.jar", asm.url)
        assertNull(asm.sha1, "no sha1 published: fetched on https alone")
    }

    @Test
    fun `a released build in an ivy repository is the newest one's own entry, held to its md5`() = runTest {
        // The latest entry names a shortened file the repository does not serve.
        val profile = resolver(mutableListOf()).resolve("1.7.10", "")
        assertEquals("1.7.10_04", profile.version)
        val jar = profile.libraries.first { it.coord.groupArtifact == "com.mumfrey:liteloader" }
        assertEquals("https://dl.test/versions/com/mumfrey/liteloader/1.7.10_04/liteloader-1.7.10_04.jar", jar.url)
        assertEquals("63ada46e63ada46e63ada46e63ada46e", jar.md5)
    }

    /** Alone, its tweaker leaves the game in the home folder, with the mods and the worlds of the pack out of sight. */
    @Test
    fun `before 1_6 the tweaker of vanilla runs beside it, on a launchwrapper that runs two, kept profile or not`() = runTest {
        val cacheDir = Files.createTempDirectory("liteloader-cache")
        try {
            var online = true
            val r = resolver(mutableListOf(), cacheDir) { online }
            val fetched = r.resolve("1.5.2", "")
            online = false
            for (profile in listOf(fetched, r.resolve("1.5.2", "1.5.2_01"))) {
                assertEquals(
                    listOf("--tweakClass", "com.mumfrey.liteloader.launch.LiteLoaderTweaker", "--tweakClass", "net.minecraft.launchwrapper.VanillaTweaker"),
                    profile.gameArgs,
                )
                assertEquals(listOf("1.5.2_01", "1.8", "4.1"), profile.libraries.map { it.coord.version })
                val wrapper = profile.libraries.single { it.coord.groupArtifact == "net.minecraft:launchwrapper" }
                assertEquals("https://libraries.minecraft.net/net/minecraft/launchwrapper/1.8/launchwrapper-1.8.jar", wrapper.url)
                assertEquals(40, wrapper.sha1?.length)
            }
        } finally {
            cacheDir.toFile().deleteRecursively()
        }

        val later = resolver(mutableListOf()).resolve("1.7.10", "")
        assertEquals(listOf("--tweakClass", "com.mumfrey.liteloader.launch.LiteLoaderTweaker"), later.gameArgs)
        assertEquals("1.11", later.libraries.single { it.coord.groupArtifact == "net.minecraft:launchwrapper" }.coord.version)
    }

    @Test
    fun `a sha1 that could not be fetched fails the resolve instead of being kept as none`() = runTest {
        val engine = MockEngine { req ->
            val url = req.url.toString()
            when {
                url == "https://index.test/versions.json" -> respond(index, HttpStatusCode.OK)
                url.endsWith("/1.12.2-SNAPSHOT/maven-metadata.xml") -> respond(metadata, HttpStatusCode.OK)
                url.endsWith(".sha1") -> respond("busy", HttpStatusCode.ServiceUnavailable)
                else -> respond("nope", HttpStatusCode.NotFound)
            }
        }
        val r = LiteLoaderResolver(setup(engine), "https://index.test/versions.json")
        assertFailsWith<IOException> { r.resolve("1.12.2", "") }
    }

    @Test
    fun `a version LiteLoader never served is refused by name`() = runTest {
        val e = assertFailsWith<IOException> { resolver(mutableListOf()).resolve("1.16.5", "") }
        assertTrue("1.16.5" in e.message.orEmpty())
        assertFailsWith<IOException> { resolver(mutableListOf()).resolve("1.12.2", "1.12.2-RELEASE") }
    }

    @Test
    fun `a named build relaunches from the kept profile with the network gone`() = runTest {
        val cacheDir = Files.createTempDirectory("liteloader-cache")
        try {
            var online = true
            val r = resolver(mutableListOf(), cacheDir) { online }
            r.resolve("1.12.2", "")
            online = false
            val again = r.resolve("1.12.2", "1.12.2-SNAPSHOT")
            assertEquals("1.12.2-SNAPSHOT", again.version)
            assertEquals(3, again.libraries.size)
        } finally {
            cacheDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `the versions on offer are the index's for that game version`() = runTest {
        val options = resolver(mutableListOf()).availableVersions("1.12.2")
        assertEquals(listOf(LoaderVersionOption("1.12.2-SNAPSHOT", stable = false)), options)
        assertEquals(listOf("1.7.10_04", "1.7.10_00"), resolver(mutableListOf()).availableVersions("1.7.10").map { it.version })
    }
}
