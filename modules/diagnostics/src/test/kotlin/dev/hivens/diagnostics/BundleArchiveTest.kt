package dev.hivens.diagnostics

import dev.hivens.actions.ActionRing
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipFile
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteRecursively
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The bundle is what a person is told to attach to a public issue, so what it does not carry is pinned. */
class BundleArchiveTest {

    private val data: Path = Files.createTempDirectory("nexira-bundle-test-")

    @OptIn(ExperimentalPathApi::class)
    @AfterTest
    fun teardown() {
        data.deleteRecursively()
        ActionRing.clear()
    }

    private fun made(switchedOff: Set<String> = emptySet(), renderer: String = "unknown"): Map<String, String> =
        ZipFile(BundleArchive.make(data, switchedOff, renderer).toFile()).use { zip ->
            zip.entries().asSequence().associate { it.name to zip.getInputStream(it).readBytes().decodeToString() }
        }

    @Test
    fun `no entry names a token or the account, wherever either was written`() {
        val token = "a3f19c7b42e08d5169bc0724fe3a81d0"
        val home = System.getProperty("user.home")
        val line = "Auth call failed: accessToken=$token, see $home/nexira/db"
        Files.writeString(Files.createDirectories(logsIn(data)).resolve("launcher.log"), line)
        Files.writeString(Files.createDirectories(crashesIn(data)).resolve("crash-1.txt"), line)
        ActionRing.record(line)

        val bundle = made()

        assertEquals(setOf("system-info.txt", "action-ring.txt", "logs/launcher.log", "crash-reports/crash-1.txt"), bundle.keys)
        bundle.forEach { (name, text) ->
            assertFalse(token in text, "$name carries the token")
            assertFalse(home in text, "$name names the home folder")
            assertTrue("~" in text, "$name keeps the rest of the path")
        }
    }

    @Test
    fun `it says what recovery switched off and what the window is drawn by`() {
        val told = made(setOf("tray", "skinema"), "SOFTWARE_FAST").getValue("system-info.txt")
        assertTrue("Modules off: skinema, tray" in told && "Renderer   : SOFTWARE_FAST" in told, told)
        assertTrue("Modules off: (none)" in made().getValue("system-info.txt"))
    }

    @Test
    fun `a log that cannot be read is named in its place, and the rest is there`() {
        Files.write(Files.createDirectories(logsIn(data)).resolve("game.log"), byteArrayOf(0x41, 0xC3.toByte(), 0x28))
        Files.writeString(logsIn(data).resolve("launcher.log"), "fine")
        val bundle = made()
        assertTrue(bundle.getValue("logs/game.log").startsWith("<unreadable: "), bundle.getValue("logs/game.log"))
        assertEquals("fine", bundle.getValue("logs/launcher.log"))
    }
}
