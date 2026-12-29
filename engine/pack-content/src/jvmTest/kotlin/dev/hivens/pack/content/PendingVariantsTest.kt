package dev.hivens.pack.content

import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PendingVariantsTest {

    private val temps = mutableListOf<Path>()

    @AfterTest
    fun cleanup() = temps.forEach { it.toFile().deleteRecursively() }

    private fun tempDir(p: String) = Files.createTempDirectory(p).also { temps.add(it) }

    private val reqBytes = "REQUIRED".toByteArray()
    private val optBytes = "OPTIONAL".toByteArray()

    /**
     * The update case: the new copy of a switched-off mod arrived under the disabled
     * name, and the old active jar could not be removed beside it.
     */
    @Test
    fun `an update's leftover is dropped at the next launch while its replacement is there`() = runTest {
        val dir = tempDir("pending-drop")
        val mods = Files.createDirectories(dir.resolve("mods"))
        Files.write(mods.resolve("opt.jar"), "OLD".toByteArray())
        Files.write(mods.resolve("opt.jar.disabled"), optBytes)
        PendingVariants.update(dir, set = listOf(PendingVariants.Op.Drop("opt.jar")))

        PendingVariants.settleLocked(dir)

        assertFalse(Files.exists(mods.resolve("opt.jar")), "the stale active jar is gone")
        assertContentEquals(optBytes, Files.readAllBytes(mods.resolve("opt.jar.disabled")), "the new copy is untouched")
    }

    @Test
    fun `a leftover with no replacement beside it is the only copy and stays`() = runTest {
        val dir = tempDir("pending-drop-alone")
        val mods = Files.createDirectories(dir.resolve("mods"))
        Files.write(mods.resolve("opt.jar"), "OLD".toByteArray())
        PendingVariants.update(dir, set = listOf(PendingVariants.Op.Drop("opt.jar")))

        PendingVariants.settleLocked(dir)

        assertTrue(Files.exists(mods.resolve("opt.jar")))
        assertFalse(Files.exists(dir.resolve(PendingVariants.FILE_NAME)), "and the entry is done with")
    }

    @Test
    fun `a pending entry cannot name anything but one file's own two names in its own folder`() = runTest {
        val dir = tempDir("pending-asset-bounds")
        Files.createDirectories(dir.resolve("resourcepacks/nested"))
        Files.write(dir.resolve("resourcepacks/a.zip"), "A".toByteArray())
        Files.write(dir.resolve("resourcepacks/nested/b.zip"), "B".toByteArray())
        Files.writeString(
            dir.resolve(PendingVariants.FILE_NAME),
            "move\tresourcepacks/a.zip\tshaderpacks/a.zip.disabled\nmove\tresourcepacks/nested/b.zip\tresourcepacks/nested/b.zip.disabled",
        )

        PendingVariants.settleLocked(dir)

        assertTrue(Files.exists(dir.resolve("resourcepacks/a.zip")), "a move across folders is not honoured")
        assertTrue(Files.exists(dir.resolve("resourcepacks/nested/b.zip")), "nor one below the folder")
    }

    @Test
    fun `a pending entry cannot name anything but a mod's own two names`() = runTest {
        val dir = tempDir("pending-bounds")
        val mods = Files.createDirectories(dir.resolve("mods"))
        Files.write(mods.resolve("req.jar"), reqBytes)
        Files.writeString(dir.resolve(PendingVariants.FILE_NAME), "move\tmods/req.jar\tmods/other.jar\ndrop\tconfig/x.cfg")

        PendingVariants.settleLocked(dir)

        assertTrue(Files.exists(mods.resolve("req.jar")), "a move between unrelated names is not honoured")
    }
}
