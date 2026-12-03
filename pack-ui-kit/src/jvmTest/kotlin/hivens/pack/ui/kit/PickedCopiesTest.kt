package hivens.pack.ui.kit

import hivens.widget.api.PickedFile
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.FileTime
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlin.io.path.createTempDirectory
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Picked files turned into files on disk: used in place where they have a path, copied and cleaned up where not. */
class PickedCopiesTest {

    private val dataDir: Path = createTempDirectory("picked-copies")

    @AfterTest
    fun cleanUp() {
        val _ = dataDir.toFile().deleteRecursively()
    }

    /** A file as a phone's document provider hands it over: a name and a stream, no path. */
    private class Streamed(override val name: String, private val bytes: () -> InputStream) : PickedFile {
        constructor(name: String, text: String) : this(name, { ByteArrayInputStream(text.toByteArray()) })
        override val extension: String get() = name.substringAfterLast('.', "")
        override val path: String? get() = null
        override fun openStream(): InputStream = bytes()
    }

    /** A file as the desktop hands it over, with its path. */
    private class OnDisk(private val file: Path) : PickedFile {
        override val name: String get() = file.name
        override val extension: String get() = name.substringAfterLast('.', "")
        override val path: String get() = file.toString()
        override fun openStream(): InputStream = Files.newInputStream(file)
    }

    @Test
    fun `a file with a path is used where it is`() = runBlocking {
        val own = dataDir.resolve("own.jar").also { it.writeText("mine") }
        val copies = PickedCopies.scratch(dataDir)

        val local = copies.onDisk(listOf(OnDisk(own)))

        assertEquals(listOf(own), local.paths)
        assertNull(local.folder)
        assertFalse(copies.dir.exists(), "nothing was copied, so nothing was made")
        local.discard()
        assertEquals("mine", own.readText(), "the person's own file is never touched")
    }

    @Test
    fun `a file with no path is copied under its own name and discarded after`() = runBlocking {
        val copies = PickedCopies.scratch(dataDir)

        val local = copies.onDisk(listOf(Streamed("sodium-0.5.jar", "jar bytes"), Streamed("sodium-0.5.jar", "other bytes")))

        assertEquals(listOf("sodium-0.5.jar", "sodium-0.5.jar"), local.paths.map { it.name }, "names kept, the same name twice included")
        assertEquals(listOf("jar bytes", "other bytes"), local.paths.map { it.readText() })
        assertTrue(local.paths.all { it.startsWith(copies.dir) })
        local.discard()
        assertTrue(local.paths.none { it.exists() })
        assertEquals(emptyList(), copies.dir.listDirectoryEntries(), "the pick's folder went with it")
    }

    @Test
    fun `a file that cannot be read is left out and the rest are copied`() = runBlocking {
        val copies = PickedCopies.scratch(dataDir)
        val broken = Streamed("broken.jar") { throw IOException("the provider went away") }

        val local = copies.onDisk(listOf(broken, Streamed("fine.jar", "ok")))

        assertEquals(listOf("fine.jar"), local.paths.map { it.name })
        local.discard()
    }

    @Test
    fun `a name that would leave the folder is cut to its last part`() = runBlocking {
        val copies = PickedCopies.scratch(dataDir)

        val local = copies.onDisk(listOf(Streamed("../../evil.png", "x"), Streamed("..", "y")))

        assertEquals(listOf("evil.png", "picked"), local.paths.map { it.name })
        assertTrue(local.paths.all { it.normalize().startsWith(copies.dir) })
        local.discard()
    }

    @Test
    fun `a scratch copy left by a use that never finished is cleared by the next`() = runBlocking {
        val now = Instant.now()
        val copies = PickedCopies.scratch(dataDir) { now }
        val stale = copies.onDisk(listOf(Streamed("old.mrpack", "old")))
        val recent = copies.onDisk(listOf(Streamed("recent.mrpack", "recent")))
        val staleFolder = assertNotNull(stale.folder)
        val _ = Files.setLastModifiedTime(staleFolder, FileTime.from(now.minus(2, ChronoUnit.DAYS)))
        val _ = Files.setLastModifiedTime(assertNotNull(recent.folder), FileTime.from(now.minus(1, ChronoUnit.HOURS)))

        val next = copies.onDisk(listOf(Streamed("new.mrpack", "new")))

        assertFalse(staleFolder.exists(), "older than a day is abandoned")
        assertTrue(recent.paths.single().exists(), "an import still running keeps its copy")
        assertTrue(next.paths.single().exists())
    }

    @Test
    fun `the audio copies keep only the newest pick`() = runBlocking {
        val copies = PickedCopies.audio(dataDir)
        val first = copies.onDisk(listOf(Streamed("a.mp3", "a"), Streamed("b.mp3", "b")))
        copies.keepOnly(first)
        assertTrue(first.paths.all { it.exists() }, "the queue's own copies stay")

        val second = copies.onDisk(listOf(Streamed("c.flac", "c")))
        copies.keepOnly(second)

        assertTrue(first.paths.none { it.exists() }, "the queue they were picked for is gone")
        assertEquals("c", second.paths.single().readText())
        assertEquals(listOf(second.folder), copies.dir.listDirectoryEntries())
    }

    @Test
    fun `a cancelled copy leaves nothing behind`() = runBlocking {
        val copies = PickedCopies.scratch(dataDir)
        val reading = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val slow = Streamed("slow.jar") {
            object : InputStream() {
                var sent = false
                override fun read(): Int {
                    if (!sent) {
                        reading.complete(Unit)
                        runBlocking { release.await() }
                        sent = true
                        return 'x'.code
                    }
                    return -1
                }
            }
        }

        val copy = async(Dispatchers.Default, start = CoroutineStart.UNDISPATCHED) { copies.onDisk(listOf(slow)) }
        withTimeout(5_000) { reading.await() }
        copy.cancel()
        release.complete(Unit)
        val _ = runCatching { copy.await() }

        assertEquals(emptyList(), copies.dir.listDirectoryEntries())
    }
}
