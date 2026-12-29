package dev.hivens.news.curated

import dev.hivens.files.readUtf8
import dev.hivens.news.api.NewsFeed
import dev.hivens.news.api.NewsItem
import dev.hivens.news.api.NewsPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.file.Files
import java.nio.file.Path

/**
 * The pool in [own] where that file is there, and the one that ships otherwise. One entry a line, blank lines and `#`
 * comments skipped, the whole pool one page.
 */
class CuratedFeed(private val own: Path?) : NewsFeed {

    override suspend fun page(page: Int): NewsPage {
        if (page > 1) return NewsPage(emptyList())
        val text = withContext(Dispatchers.IO) {
            if (own != null && Files.isRegularFile(own)) readUtf8(own) else shipped()
        }
        return NewsPage(
            text.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith('#') }
                .distinct()
                .map { NewsItem(id = it, title = it) }
                .toList(),
        )
    }

    private fun shipped(): String =
        checkNotNull(javaClass.getResourceAsStream("/news/curated.txt")) { "the pool is missing from the build" }.use { it.readBytes().decodeToString() }
}
