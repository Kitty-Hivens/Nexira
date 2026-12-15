package dev.hivens.app.files

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import kotlin.io.path.div
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.condition.EnabledOnOs
import org.junit.jupiter.api.condition.OS

class FolderMoveTest {

    private lateinit var workDir: Path
    private lateinit var confFile: Path
    private lateinit var source: Path
    private lateinit var target: Path

    @BeforeTest
    fun setup() {
        workDir = Files.createTempDirectory("nexira-mover-test-")
        confFile = workDir / "bootstrap.conf"
        source = workDir / "source"
        target = workDir / "target"
        Files.createDirectories(source)
        // Populate source with a couple of nested files to exercise the
        // recursive copy.
        Files.createDirectories(source / "subdir")
        Files.writeString(source / "credentials.json", """{"username":"test"}""")
        Files.writeString(source / "subdir" / "nested.txt", "nested content")
    }

    @AfterTest
    fun teardown() {
        Files.walk(workDir).use { walk ->
            walk.sorted(Comparator.reverseOrder()).forEach { entry -> Files.deleteIfExists(entry) }
        }
    }

    // ── schedule() ────────────────────────────────────────────────────────

    @Test
    fun `schedule writes pending source and target to conf`() {
        assertTrue(FolderMove(FolderConf(confFile)).schedule(source, target))

        val conf = FolderConf(confFile).read()
        assertEquals(source.toAbsolutePath().toString(), conf[FolderConf.PENDING_SOURCE])
        assertEquals(target.toAbsolutePath().toString(), conf[FolderConf.PENDING_TARGET])
        // data-dir key NOT yet set -- only on successful apply.
        assertNull(conf[FolderConf.FOLDER])
    }

    @Test
    fun `schedule refuses same source and target (no-op)`() {
        assertFalse(FolderMove(FolderConf(confFile)).schedule(source, source))
        assertEquals(emptyMap(), FolderConf(confFile).read())
    }

    @Test
    fun `schedule refuses target inside source (would recurse during copy)`() {
        val nested = source / "subdir-as-new-data"
        assertFalse(FolderMove(FolderConf(confFile)).schedule(source, nested))
        assertEquals(emptyMap(), FolderConf(confFile).read())
    }

    // ── applyPending() ────────────────────────────────────────────────────

    @Test
    fun `applyPending copies tree, deletes source, commits new data-dir`() {
        FolderMove(FolderConf(confFile)).schedule(source, target)
        FolderMove(FolderConf(confFile)).applyPending()

        // Target has the files
        assertTrue(Files.exists(target / "credentials.json"))
        assertEquals("""{"username":"test"}""", Files.readString(target / "credentials.json"))
        assertTrue(Files.exists(target / "subdir" / "nested.txt"))
        assertEquals("nested content", Files.readString(target / "subdir" / "nested.txt"))

        // Source is gone
        assertFalse(Files.exists(source))

        // Conf reflects committed state -- pending cleared, data-dir set
        val conf = FolderConf(confFile).read()
        assertEquals(target.toAbsolutePath().toString(), conf[FolderConf.FOLDER])
        assertNull(conf[FolderConf.PENDING_SOURCE])
        assertNull(conf[FolderConf.PENDING_TARGET])
    }

    @Test
    fun `applyPending when no pending is recorded -- no-op`() {
        // Empty conf -- should silently do nothing.
        FolderMove(FolderConf(confFile)).applyPending()
        // Source untouched.
        assertTrue(Files.exists(source / "credentials.json"))
        assertFalse(Files.exists(target))
    }

    @Test
    fun `applyPending is idempotent -- source already moved, commits target as data-dir`() {
        // Simulate: previous apply succeeded for the copy but crashed
        // before clearing pending markers. On re-run, source is gone but
        // target has the data.
        FolderMove(FolderConf(confFile)).schedule(source, target)
        Files.createDirectories(target)
        Files.writeString(target / "credentials.json", """{"username":"test"}""")
        Files.walk(source).use { walk ->
            walk.sorted(Comparator.reverseOrder()).forEach { entry -> Files.deleteIfExists(entry) }
        }

        FolderMove(FolderConf(confFile)).applyPending()

        val conf = FolderConf(confFile).read()
        assertEquals(target.toAbsolutePath().toString(), conf[FolderConf.FOLDER])
        assertNull(conf[FolderConf.PENDING_SOURCE])
    }

    @Test
    fun `applyPending refuses to overwrite populated target -- clears pending`() {
        FolderMove(FolderConf(confFile)).schedule(source, target)
        // Pre-populate target with unrelated data.
        Files.createDirectories(target)
        Files.writeString(target / "stranger.txt", "this is not the launcher's data")

        FolderMove(FolderConf(confFile)).applyPending()

        // Source untouched
        assertTrue(Files.exists(source / "credentials.json"))
        // Target stranger file untouched
        assertEquals("this is not the launcher's data", Files.readString(target / "stranger.txt"))
        // Launcher files NOT copied into target (refused)
        assertFalse(Files.exists(target / "credentials.json"))
        // Pending cleared so we don't infinitely retry
        val conf = FolderConf(confFile).read()
        assertNull(conf[FolderConf.PENDING_SOURCE])
        assertNull(conf[FolderConf.FOLDER], "no commit on refused apply")
    }

    /**
     * On Windows this process holds files in the source open, so deleting it can fail
     * partway. Deleting before the commit left a half-deleted source as the data dir
     * and the complete copy unused, and the next start refused the populated target.
     */
    @Test
    @EnabledOnOs(OS.LINUX, OS.MAC)
    fun `a source that will not delete still leaves the move committed, and goes at the next start`() {
        FolderMove(FolderConf(confFile)).schedule(source, target)
        val stuck = source / "subdir"
        Files.setPosixFilePermissions(stuck, PosixFilePermissions.fromString("r-xr-xr-x"))
        try {
            FolderMove(FolderConf(confFile)).applyPending()
            assumeTrue(Files.exists(stuck / "nested.txt"), "the directory could be emptied anyway (running as root)")

            val conf = FolderConf(confFile).read()
            assertEquals(target.toAbsolutePath().toString(), conf[FolderConf.FOLDER])
            assertEquals(source.toAbsolutePath().toString(), conf[FolderConf.STALE_SOURCE])
            assertEquals("nested content", Files.readString(target / "subdir" / "nested.txt"))
        } finally {
            Files.setPosixFilePermissions(stuck, PosixFilePermissions.fromString("rwxr-xr-x"))
        }

        FolderMove(FolderConf(confFile)).applyPending()

        assertFalse(Files.exists(source))
        assertNull(FolderConf(confFile).read()[FolderConf.STALE_SOURCE])
    }

    /** The guard against a populated target used to refuse the move's own unfinished copy for good. */
    @Test
    fun `an unfinished copy from an earlier start is copied again rather than refused`() {
        FolderMove(FolderConf(confFile)).schedule(source, target)
        Files.createDirectories(target)
        Files.writeString(target / FolderMove.IN_PROGRESS_MARKER, source.toString())
        Files.writeString(target / "credentials.json", "half")

        FolderMove(FolderConf(confFile)).applyPending()

        assertEquals("""{"username":"test"}""", Files.readString(target / "credentials.json"))
        assertFalse(Files.exists(target / FolderMove.IN_PROGRESS_MARKER))
        assertEquals(target.toAbsolutePath().toString(), FolderConf(confFile).read()[FolderConf.FOLDER])
    }

    @Test
    @EnabledOnOs(OS.LINUX, OS.MAC)
    fun `a copy that fails is removed and the move is tried again next start`() {
        FolderMove(FolderConf(confFile)).schedule(source, target)
        val unreadable = source / "subdir" / "nested.txt"
        Files.setPosixFilePermissions(unreadable, PosixFilePermissions.fromString("---------"))
        try {
            FolderMove(FolderConf(confFile)).applyPending()
            assumeTrue(!Files.exists(target / "subdir" / "nested.txt"), "the file could be read anyway (running as root)")
            assertTrue(Files.exists(source / "credentials.json"))
            assertEquals(source.toAbsolutePath().toString(), FolderConf(confFile).read()[FolderConf.PENDING_SOURCE])
        } finally {
            Files.setPosixFilePermissions(unreadable, PosixFilePermissions.fromString("rw-r--r--"))
        }

        FolderMove(FolderConf(confFile)).applyPending()

        assertEquals("nested content", Files.readString(target / "subdir" / "nested.txt"))
        assertEquals(target.toAbsolutePath().toString(), FolderConf(confFile).read()[FolderConf.FOLDER])
    }

    /** `.lock` is held under a mandatory lock on Windows, and a read of it failed the whole copy. */
    @Test
    fun `the running process's own files are not carried into the new directory`() {
        Files.writeString(source / ".lock", "")
        Files.writeString(source / ".lock.pid", "123")
        FolderMove(FolderConf(confFile)).schedule(source, target)

        FolderMove(FolderConf(confFile)).applyPending()

        assertFalse(Files.exists(target / ".lock"))
        assertFalse(Files.exists(target / ".lock.pid"))
        assertEquals(target.toAbsolutePath().toString(), FolderConf(confFile).read()[FolderConf.FOLDER])
    }
}
