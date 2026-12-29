package dev.hivens.launch

import dev.hivens.launch.api.loader.MavenCoord
import dev.hivens.launch.runtime.loader.ResolvedLibrary
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.io.path.createTempDirectory
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.outputStream
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.w3c.dom.Element

/** The game's log4j, held to a configuration in which a line of chat is written and not run. */
class GameLogConfigTest {
    private val dir: Path = createTempDirectory("game-log")
    private val logs = GameLogConfig(dir)

    @AfterTest
    fun cleanUp() {
        dir.toFile().deleteRecursively()
    }

    private fun library(version: String, jar: Path = dir.resolve("log4j-core-$version.jar")) =
        listOf(ResolvedLibrary(MavenCoord("org.apache.logging.log4j", "log4j-core", version), jar))

    private fun configOf(args: List<String>): Path = Path.of(args.single { it.startsWith("-Dlog4j.configurationFile=") }.substringAfter('='))

    @Test
    fun `the versions with the fault are given one, and no other`() {
        for (version in listOf("2.0-beta9", "2.8.1", "2.11.2", "2.14.1")) assertTrue(Files.isRegularFile(configOf(logs.argsFor(library(version)))), version)
        for (version in listOf("2.15.0", "2.17.0", "2.25.2", "1.2.17", "3.0.0")) assertEquals(emptyList(), logs.argsFor(library(version)), version)
        assertEquals(emptyList(), logs.argsFor(emptyList()))
    }

    @Test
    fun `a message is left as it is where the pattern can say so, and dropped with its lookup where it cannot`() {
        val old = configOf(logs.argsFor(library("2.0-beta9"))).readText()
        assertTrue("RegexFilter" in old && "{nolookups}" !in old, old)
        val later = configOf(logs.argsFor(library("2.8.1"))).readText()
        assertTrue("RegexFilter" !in later, later)
        assertFalse(Regex("%msg(?!\\{nolookups})").containsMatchIn(later), "a pattern without it is the fault itself: $later")
        assertTrue("-Dlog4j2.formatMsgNoLookups=true" in logs.argsFor(library("2.14.1")), "and the switch of its own from the version that has one")
        assertEquals(1, logs.argsFor(library("2.8.1")).size)
    }

    @Test
    fun `it is a configuration, in every shape it takes`() {
        for (leaves in listOf(true, false)) for (debug in listOf(true, false)) {
            val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(GameLogConfig.config(leaves, debug).byteInputStream()).documentElement
            assertEquals(if (debug) 2 else 1, root.getElementsByTagName("RollingRandomAccessFile").length)
            assertEquals(if (debug) 3 else 2, root.getElementsByTagName("AppenderRef").length)
        }
    }

    @Test
    fun `a file is rolled by time only where its archive is named by a date`() {
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(GameLogConfig.config(leavesMessages = true, debugLog = true).byteInputStream()).documentElement
        val files = root.getElementsByTagName("RollingRandomAccessFile")
        for (file in (0 until files.length).map { files.item(it) as Element }) {
            val byTime = file.getElementsByTagName("TimeBasedTriggeringPolicy").length > 0
            assertEquals("%d{" in file.getAttribute("filePattern"), byTime, file.getAttribute("name"))
        }
    }

    @Test
    fun `a debug log is kept where the loader's own configuration has one`() {
        val forge = dir.resolve("forge.jar")
        ZipOutputStream(forge.outputStream()).use { it.putNextEntry(ZipEntry("log4j2.xml")); it.closeEntry() }
        val libraries = library("2.8.1") + ResolvedLibrary(MavenCoord("net.minecraftforge", "forge", "14.23.5.2847"), forge)
        assertTrue("logs/debug.log" in configOf(logs.argsFor(libraries)).readText())
        assertTrue("logs/debug.log" !in configOf(logs.argsFor(library("2.8.1"))).readText())
    }

    @Test
    fun `one that was changed on the disk is written again`() {
        val file = configOf(logs.argsFor(library("2.8.1")))
        val written = file.readText()
        file.writeText(written.replace("{nolookups}", ""))
        assertEquals(file, configOf(logs.argsFor(library("2.8.1"))))
        assertEquals(written, file.readText())
        assertEquals(1, file.parent.listDirectoryEntries().size)
    }
}
