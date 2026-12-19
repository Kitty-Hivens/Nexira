package dev.hivens.news.feed

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import dev.hivens.news.api.NewsFeed
import dev.hivens.news.api.NewsPolicy
import dev.hivens.news.api.NewsItem
import dev.hivens.news.api.NewsPage
import dev.hivens.themes.Themes
import dev.hivens.ui.FRAME_NANOS
import dev.hivens.ui.onEventThread
import dev.hivens.ui.theme.NxThemed
import dev.hivens.scope.LocalCommandRegistry
import dev.hivens.scope.CommandRegistry
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

/**
 * The rail swaps its channel in place. What was loaded belongs to the channel it
 * came from, so the new one is asked for its own first page rather than shown
 * under the old one's rows.
 */
@Tag("integration")
class CompactNewsFeedChannelTest {

    private val commands = CommandRegistry()

    private class CountingFeed(private val title: String) : NewsFeed {
        val firstPages = AtomicInteger()
        override val policy = NewsPolicy()
        override suspend fun page(page: Int, forceRefresh: Boolean): NewsPage {
            if (page == 1) firstPages.incrementAndGet()
            return NewsPage(items = listOf(NewsItem(id = 1, title = title)), page = page, totalPages = 1)
        }
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun `a new channel loads its own first page`() {
        val upstream = CountingFeed("upstream")
        val curated = CountingFeed("curated")
        val feed = mutableStateOf<NewsFeed>(upstream)
        // Built and drawn on the event thread: the rail subscribes a snapshotFlow.
        val scene = onEventThread {
            ImageComposeScene(320, 300, density = Density(1f)) {
                CompositionLocalProvider(LocalCommandRegistry provides commands) {
                    NxThemed(Themes.default, dark = true) { CompactNewsFeed(baseUrl = "https://example.invalid", maxItems = 4, feed = feed.value) }
                }
            }
        }
        var t = 0L
        fun pump() = repeat(20) {
            onEventThread { scene.render(t).close() }
            t += FRAME_NANOS
            Thread.sleep(5)
        }

        pump()
        assertTrue(upstream.firstPages.get() > 0, "the first channel never loaded")
        onEventThread { feed.value = curated }
        pump()
        onEventThread { scene.close() }

        assertTrue(curated.firstPages.get() > 0, "the old channel's rows stayed up under the new one")
    }
}
