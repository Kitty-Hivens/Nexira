package dev.hivens.app.files

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.div
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FolderConfTest {

    private lateinit var workDir: Path
    private lateinit var confFile: Path

    @BeforeTest
    fun setup() {
        workDir = Files.createTempDirectory("nexira-bootstrap-test-")
        confFile = workDir / ".nexira.conf"
    }

    @AfterTest
    fun teardown() {
        Files.walk(workDir).use { walk ->
            walk.sorted(Comparator.reverseOrder()).forEach { entry -> Files.deleteIfExists(entry) }
        }
    }

    @Test
    fun `read on missing file -- returns empty map, doesn't throw`() {
        assertEquals(emptyMap(), FolderConf(confFile).read())
    }

    @Test
    fun `write then read -- round-trips known keys`() {
        FolderConf(confFile).write(mapOf(
            FolderConf.FOLDER to "/tmp/custom-nexira-data",
        ))

        val read = FolderConf(confFile).read()
        assertEquals("/tmp/custom-nexira-data", read[FolderConf.FOLDER])
    }

    @Test
    fun `write skips blank values`() {
        FolderConf(confFile).write(mapOf(
            FolderConf.FOLDER to "/tmp/data",
            FolderConf.PENDING_SOURCE to "",
            FolderConf.PENDING_TARGET to "   ",
        ))

        val read = FolderConf(confFile).read()
        assertEquals(1, read.size, "blank values must not be persisted")
        assertEquals("/tmp/data", read[FolderConf.FOLDER])
    }

    @Test
    fun `malformed lines are silently ignored`() {
        Files.writeString(confFile, """
            data-dir=/tmp/valid
            this-line-has-no-equals
            =leading-equals-value
            # comment-style line
            data-dir-pending-source=/tmp/old
        """.trimIndent())

        val read = FolderConf(confFile).read()
        assertEquals(2, read.size, "only well-formed key=value lines kept")
        assertEquals("/tmp/valid", read[FolderConf.FOLDER])
        assertEquals("/tmp/old", read[FolderConf.PENDING_SOURCE])
    }

    @Test
    fun `update reads, mutates, writes back`() {
        FolderConf(confFile).write(mapOf(FolderConf.FOLDER to "/tmp/v1"))

        FolderConf(confFile).update { it[FolderConf.FOLDER] = "/tmp/v2" }

        assertEquals("/tmp/v2", FolderConf(confFile).read()[FolderConf.FOLDER])
    }

    @Test
    fun `update can remove keys`() {
        FolderConf(confFile).write(mapOf(
            FolderConf.FOLDER to "/tmp/data",
            FolderConf.PENDING_SOURCE to "/tmp/old",
        ))

        FolderConf(confFile).update { it.remove(FolderConf.PENDING_SOURCE) }

        val read = FolderConf(confFile).read()
        assertEquals("/tmp/data", read[FolderConf.FOLDER])
        assertNull(read[FolderConf.PENDING_SOURCE])
    }

    @Test
    fun `write creates parent directory if missing`() {
        val nested = workDir / "sub" / "dir" / ".nexira.conf"
        FolderConf(nested).write(mapOf(FolderConf.FOLDER to "/tmp/x"))
        assertTrue(Files.exists(nested))
        assertEquals("/tmp/x", FolderConf(nested).read()[FolderConf.FOLDER])
    }
}
