package dev.hivens.update.sets
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A launcher put in place by an older one's whole-file update keeps itself, and what that update left goes. */
class WholeFileUpdateLeftoversTest {

    private val dir: Path = createTempDirectory("whole-file-leftovers")

    @AfterTest
    fun cleanUp() {
        val _ = dir.toFile().deleteRecursively()
    }

    private fun file(name: String, text: String = name): Path = Files.writeString(dir.resolve(name), text)

    @Test
    fun `a launcher on probation ends it, and the version it replaced goes`() {
        val exe = file("Nexira-x86_64.AppImage", "NEW")
        val backup = file("Nexira-x86_64.AppImage.backup", "OLD")
        val pending = file("Nexira-x86_64.AppImage.update-pending", "")

        WholeFileUpdateLeftovers.endProbation(exe)

        assertFalse(Files.exists(pending), "with the marker there the watchdog would put the old version back")
        assertFalse(Files.exists(backup))
        assertEquals("NEW", Files.readString(exe))
    }

    @Test
    fun `a launcher not on probation leaves a backup the person keeps alone`() {
        val exe = file("Nexira-x86_64.AppImage", "CURRENT")
        val backup = file("Nexira-x86_64.AppImage.backup", "SOMETHING THE USER KEPT")

        WholeFileUpdateLeftovers.endProbation(exe)

        assertEquals("SOMETHING THE USER KEPT", Files.readString(backup))
    }

    @Test
    fun `a launcher that handed its start over ends the probation of the file it was started from`() {
        val exe = file("Nexira-x86_64.AppImage", "NEW")
        val backup = file("Nexira-x86_64.AppImage.backup", "OLD")
        val pending = file("Nexira-x86_64.AppImage.update-pending", "")

        WholeFileUpdateLeftovers.tidy(dir.resolve("data"), exe)

        assertFalse(Files.exists(pending))
        assertFalse(Files.exists(backup))
    }

    @Test
    fun `the old downloads go, beside the AppImage and in the data directory, and nothing else`() {
        val exe = file("Nexira-x86_64.AppImage")
        val staged = file("Nexira-x86_64.AppImage.new")
        val olderStaged = file("Nexira-2.4.5-x86_64.AppImage.new")
        val other = file("notes.txt")
        val data = Files.createDirectories(dir.resolve("data"))
        Files.createDirectories(data.resolve("updates"))
        Files.writeString(data.resolve("updates/Nexira-2.4.9-Setup.exe"), "installer")

        WholeFileUpdateLeftovers.sweep(data, exe)

        assertFalse(Files.exists(staged))
        assertFalse(Files.exists(olderStaged))
        assertFalse(Files.exists(data.resolve("updates")))
        assertTrue(Files.exists(exe) && Files.exists(other))
    }
}
