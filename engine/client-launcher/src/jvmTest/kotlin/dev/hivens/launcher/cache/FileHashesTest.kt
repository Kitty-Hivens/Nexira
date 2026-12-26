package dev.hivens.launcher.cache

import dev.hivens.cache.CacheConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.FileTime
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteRecursively
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

/** The disk is read once per file that can change. */
class FileHashesTest {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val dir: Path = Files.createTempDirectory("file-hashes")
    private val hashes = FileHashes(CacheFactory(dir, Json, scope).createInMemory("f", CacheConfig(ttlMs = Long.MAX_VALUE)))

    @OptIn(ExperimentalPathApi::class)
    @AfterTest
    fun cleanup() {
        scope.cancel()
        val _ = runCatching { dir.deleteRecursively() }
    }

    @Test
    fun `a file is hashed again only when it changes`() = runBlocking {
        val jar = Files.createTempFile(dir, "mod", ".jar")
        Files.write(jar, byteArrayOf(1, 2, 3))
        val first = hashes.sha1(jar)

        // Same bytes are read once: replace them behind the cache's back while
        // keeping size and time, and the remembered hash is still what comes back.
        val time = Files.getLastModifiedTime(jar)
        Files.write(jar, byteArrayOf(9, 9, 9))
        Files.setLastModifiedTime(jar, time)
        assertEquals(first, hashes.sha1(jar))

        // A real change moves the time, and the file is read again.
        Files.setLastModifiedTime(jar, FileTime.fromMillis(time.toMillis() + 5_000))
        val changed = hashes.sha1(jar)
        assertEquals(40, changed?.length)
        assertNotEquals(first, changed)
    }

    @Test
    fun `a file that cannot be read has no hash`() = runBlocking {
        assertNull(hashes.sha1(dir.resolve("missing.jar")))
    }
}
