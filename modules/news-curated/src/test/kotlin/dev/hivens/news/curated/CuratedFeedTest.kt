package dev.hivens.news.curated

import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createTempDirectory
import kotlin.io.path.deleteRecursively
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The pool ships with the module, and a person's own file stands in for it and grows without a rebuild. */
class CuratedFeedTest {

    private val dir: Path = createTempDirectory("curated-news")
    private val own: Path = dir.resolve(CuratedModule.POOL_FILE)

    @OptIn(ExperimentalPathApi::class)
    @AfterTest
    fun cleanUp() = dir.deleteRecursively()

    private suspend fun titles() = CuratedFeed(own).page(1).items.map { it.title }

    @Test
    fun `the pool that ships is read with nothing on disk, and with no files at all`() = runTest {
        val shipped = titles()
        assertTrue(shipped.isNotEmpty())
        assertTrue(shipped.none { it.startsWith("#") || it.isBlank() }, "comments and blank lines are not entries")
        assertEquals(shipped, CuratedFeed(null).page(1).items.map { it.title })
    }

    @Test
    fun `an entry is a line, with no date, no picture and nowhere to open`() = runTest {
        val items = CuratedFeed(own).page(1).items
        assertTrue(items.all { it.dateEpochSeconds == 0L && it.imageUrl == null && it.thumbnailUrl == null && it.url == null })
    }

    @Test
    fun `a person's own pool replaces it, and an edit shows on the next read`() = runTest {
        Files.writeString(own, "# a comment\n\nПервая строка\n")
        assertEquals(listOf("Первая строка"), titles())
        Files.writeString(own, "Первая строка\nВторая строка\nПервая строка\n")
        assertEquals(listOf("Первая строка", "Вторая строка"), titles(), "and a line written twice is one entry")
        Files.writeString(own, "# nothing but a comment\n")
        assertEquals(emptyList(), titles())
    }

    @Test
    fun `the pool is one page`() = runTest {
        assertFalse(CuratedFeed(own).page(1).hasMore)
        assertEquals(emptyList(), CuratedFeed(own).page(2).items)
    }
}
