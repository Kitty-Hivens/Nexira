package dev.hivens.loader.forge

import dev.hivens.launch.api.loader.LoaderProfile
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.utils.io.ByteReadChannel
import kotlinx.coroutines.test.runTest
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.Collections
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** The profiles of real installers of Forge up to 1.12.2, in the two shapes they come in, each with its jars left out. */
class ForgeInstallerShapesTest {

    private val asked: MutableList<String> = Collections.synchronizedList(ArrayList<String>())

    private fun fixture(name: String): String =
        javaClass.getResourceAsStream("/loader/forge/$name")!!.use { it.readBytes().decodeToString() }

    private fun zipOf(entries: Map<String, String>): ByteArray = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { zip ->
            for ((name, text) in entries) {
                zip.putNextEntry(ZipEntry(name)); zip.write(text.toByteArray(Charsets.ISO_8859_1)); zip.closeEntry()
            }
        }
    }.toByteArray()

    /** Forge's maven with one [build], whose installer holds [entries], and a sha1 beside every library at [publishes]. */
    private fun maven(build: String, entries: Map<String, String>, publishes: (url: String) -> Boolean = { true }): HttpClientEngine {
        val installer = zipOf(entries)
        return MockEngine { req ->
            val url = req.url.toString()
            asked += url
            when {
                url == "$FORGE/net/minecraftforge/forge/maven-metadata.xml" ->
                    respond("<metadata><versioning><versions><version>$build</version></versions></versioning></metadata>", HttpStatusCode.OK)
                url == "$FORGE/net/minecraftforge/forge/$build/forge-$build-installer.jar" -> respond(ByteReadChannel(installer), HttpStatusCode.OK)
                url.endsWith(".sha1") && publishes(url) -> respond("$PUBLISHED  a.jar\n", HttpStatusCode.OK)
                else -> respond("missing", HttpStatusCode.NotFound)
            }
        }
    }

    private suspend fun resolve(engine: HttpClientEngine, mcVersion: String, build: String, root: Path? = null): LoaderProfile =
        ForgeLegacyResolver(testSetup(engine, root = root), forgeMavenBase = FORGE).resolve(mcVersion, build)

    private fun LoaderProfile.library(artifact: String) = libraries.single { it.coord.artifact == artifact }

    @Test
    fun `an installer for 1_7_10 gives its profile out of install_profile`() = runTest {
        val engine = maven(
            "1.7.10-10.13.4.1614-1.7.10",
            mapOf(
                "install_profile.json" to fixture("forge-1.7.10-10.13.4.1614-install_profile.json"),
                "forge-1.7.10-10.13.4.1614-1.7.10-universal.jar" to "UNIVERSAL",
            ),
        )

        val profile = resolve(engine, "1.7.10", "10.13.4.1614")

        assertEquals("net.minecraft.launchwrapper.Launch", profile.mainClass)
        assertEquals("10.13.4.1614-1.7.10", profile.version)
        assertEquals(listOf("--tweakClass", "cpw.mods.fml.common.launcher.FMLTweaker"), profile.gameArgs)
        assertEquals(18, profile.libraries.size)

        val forge = profile.libraries.first()
        assertEquals("net/minecraftforge/forge/1.7.10-10.13.4.1614-1.7.10/forge-1.7.10-10.13.4.1614-1.7.10.jar", forge.coord.relativePath)
        assertEquals("UNIVERSAL", forge.bundled?.decodeToString())

        val scala = profile.library("scala-library")
        assertEquals("https://maven.minecraftforge.net/org/scala-lang/scala-library/2.11.1/scala-library-2.11.1.jar", scala.url)
        assertEquals("0e11da23da3eabab9f4777b9220e60d44c1aab6a", scala.sha1, "the first of its checksums is the jar's own")
        assertTrue(asked.none { "scala-library/" in it }, "a library with a checksum is not looked up")

        val wrapper = profile.library("launchwrapper")
        assertEquals("https://libraries.minecraft.net/net/minecraft/launchwrapper/1.12/launchwrapper-1.12.jar", wrapper.url)
        assertEquals(PUBLISHED, wrapper.sha1)
        assertEquals("https://maven.minecraftforge.net", profile.library("scala-continuations-library_2.11").url?.substringBefore("/org/"))
        assertTrue(profile.libraries.all { it.bundled != null || it.sha1 != null }, "nothing is fetched unchecked")
    }

    /** 1.6.4 and 1.7.2 list the whole of the game's own libraries, its natives and what only old systems take among them. */
    @Test
    fun `an installer that lists the game's own libraries leaves its natives to the vanilla base`() = runTest {
        val engine = maven(
            "1.6.4-9.11.1.1345",
            mapOf(
                "install_profile.json" to fixture("forge-1.6.4-9.11.1.1345-install_profile.json"),
                "minecraftforge-universal-1.6.4-9.11.1.1345.jar" to "UNIVERSAL",
            ),
        )

        val profile = resolve(engine, "1.6.4", "9.11.1.1345")

        assertEquals("net/minecraftforge/minecraftforge/9.11.1.1345/minecraftforge-9.11.1.1345.jar", profile.libraries.first().coord.relativePath)
        assertEquals("UNIVERSAL", profile.libraries.first().bundled?.decodeToString())
        assertTrue(profile.libraries.none { it.coord.artifact in setOf("lwjgl-platform", "jinput-platform") })
        assertEquals(1, profile.libraries.count { it.coord.artifact == "lwjgl" }, "one of the two that its rules tell apart")
    }

    @Test
    fun `a build for 1_12_2 before 2851 is read out of install_profile too`() = runTest {
        val engine = maven(
            "1.12.2-14.23.5.2847",
            mapOf(
                "install_profile.json" to fixture("forge-1.12.2-14.23.5.2847-install_profile.json"),
                "forge-1.12.2-14.23.5.2847-universal.jar" to "UNIVERSAL",
            ),
            publishes = { "libraries.minecraft.net" !in it || "trove4j" !in it },
        )

        val profile = resolve(engine, "1.12.2", "14.23.5.2847")

        assertEquals(listOf("--tweakClass", "net.minecraftforge.fml.common.launcher.FMLTweaker"), profile.gameArgs)
        assertEquals("$FORGE/net/sf/trove4j/trove4j/3.0.3/trove4j-3.0.3.jar", profile.library("trove4j").url, "one Mojang does not have is taken from Forge's maven")
        assertEquals("https://libraries.minecraft.net/java3d/vecmath/1.5.2/vecmath-1.5.2.jar", profile.library("vecmath").url)
    }

    @Test
    fun `a build for 1_12_2 with a version json is read out of it, whatever its install_profile holds`() = runTest {
        val engine = maven(
            "1.12.2-14.23.5.2860",
            mapOf(
                "install_profile.json" to """{"spec":0,"profile":"forge","libraries":[],"processors":[]}""",
                "version.json" to fixture("forge-1.12.2-14.23.5.2860-version.json"),
                "maven/net/minecraftforge/forge/1.12.2-14.23.5.2860/forge-1.12.2-14.23.5.2860.jar" to "UNIVERSAL",
            ),
        )

        val profile = resolve(engine, "1.12.2", "14.23.5.2860")

        assertEquals(22, profile.libraries.size)
        assertEquals("UNIVERSAL", profile.library("forge").bundled?.decodeToString())
        assertEquals("https://libraries.minecraft.net/lzma/lzma/0.0.1/lzma-0.0.1.jar", profile.library("lzma").url)
        assertTrue(asked.none { it.endsWith(".sha1") }, "it gives every digest itself")
    }

    @Test
    fun `an old installer relaunches from what was kept with the network gone`() = runTest {
        val root = Files.createTempDirectory("forge-old")
        try {
            val engine = maven(
                "1.7.10-10.13.4.1614-1.7.10",
                mapOf(
                    "install_profile.json" to fixture("forge-1.7.10-10.13.4.1614-install_profile.json"),
                    "forge-1.7.10-10.13.4.1614-1.7.10-universal.jar" to "UNIVERSAL",
                ),
            )
            val first = resolve(engine, "1.7.10", "10.13.4.1614", root)

            val again = resolve(MockEngine { respond("offline", HttpStatusCode.ServiceUnavailable) }, "1.7.10", "10.13.4.1614", root)

            assertEquals(first.libraries.map { Triple(it.coord, it.url, it.sha1) }, again.libraries.map { Triple(it.coord, it.url, it.sha1) })
            assertEquals("UNIVERSAL", again.libraries.first().bundled?.decodeToString())
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    /** The list of tweakers sorted while launchwrapper walks it ends the game on Java 8, before its window opens. */
    @Test
    fun `a build whose FML sorts its tweakers in place starts with LegacyJavaFixer`() = runTest {
        suspend fun profileWith(sorts: String): LoaderProfile {
            val universal = zipOf(
                mapOf(
                    "cpw/mods/fml/common/launcher/FMLInjectionAndSortingTweaker.class" to "class",
                    "cpw/mods/fml/relauncher/CoreModManager.class" to "class $sorts",
                ),
            )
            val engine = maven(
                "1.7.10-10.13.4.1614-1.7.10",
                mapOf(
                    "install_profile.json" to fixture("forge-1.7.10-10.13.4.1614-install_profile.json"),
                    "forge-1.7.10-10.13.4.1614-1.7.10-universal.jar" to universal.toString(Charsets.ISO_8859_1),
                ),
            )
            return resolve(engine, "1.7.10", "10.13.4.1614")
        }

        val mended = profileWith("java/util/Arrays")
        assertEquals(listOf("--tweakClass", "cpw.mods.fml.common.launcher.FMLTweaker"), mended.gameArgs)
        assertTrue(mended.libraries.none { it.coord.artifact == "legacyjavafixer" })

        val sorting = profileWith("java/util/Collections")
        assertEquals(mended.gameArgs + ForgeTweakerSort.ARGS, sorting.gameArgs, "behind the tweaker of FML, which the game is started through")
        assertEquals("$FORGE/net/minecraftforge/lex/legacyjavafixer/1.0/legacyjavafixer-1.0.jar", sorting.library("legacyjavafixer").url)
        assertEquals(PUBLISHED, sorting.library("legacyjavafixer").sha1)

        val tweaker = ZipInputStream(sorting.library("forge-tweaker").bundled!!.inputStream()).use { zip ->
            generateSequence { zip.nextEntry }.filterNot { it.isDirectory }.associate { it.name to zip.readBytes() }
        }
        val name = ForgeTweakerSort.ARGS.last().replace('.', '/') + ".class"
        assertEquals(setOf(name), tweaker.keys - "META-INF/MANIFEST.MF", "and nothing that stands in for launchwrapper")
        assertEquals(52, tweaker.getValue(name)[7].toInt(), "the class file version of Java 8")
    }

    @Test
    fun `an installer with neither profile is refused by name`() = runTest {
        val refused = assertFailsWith<IOException> { resolve(maven("1.7.10-1.0", mapOf("readme.txt" to "")), "1.7.10", "1.0") }
        assertTrue("1.7.10-1.0" in refused.message.orEmpty())
    }

    private companion object {
        const val FORGE = "https://forge.example"
        const val PUBLISHED = "1111111111111111111111111111111111111111"
    }
}
