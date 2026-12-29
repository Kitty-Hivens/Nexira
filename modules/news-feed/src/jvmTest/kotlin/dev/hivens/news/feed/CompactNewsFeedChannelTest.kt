package dev.hivens.news.feed

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.unit.Density
import dev.hivens.news.api.NewsChannel
import dev.hivens.news.api.NewsItem
import dev.hivens.news.api.NewsRequest
import dev.hivens.news.api.NewsState
import dev.hivens.scope.CommandRegistry
import dev.hivens.scope.LocalCommandRegistry
import dev.hivens.themes.Themes
import dev.hivens.toolkit.compose.TestScene
import dev.hivens.ui.FRAME_NANOS
import dev.hivens.ui.theme.NxThemed
import org.junit.jupiter.api.Tag
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals

/** What the rail asks for as a channel is shown, replaced, filled up to what it promises and starts over. */
@Tag("integration")
class CompactNewsFeedChannelTest {

    private val asked = CopyOnWriteArrayList<NewsRequest>()

    private fun channel(id: String, items: Int = 0, state: NewsState = NewsState.Unread, more: Boolean = false, address: String? = null) =
        NewsChannel(id, "test", id, address = address, items = List(items) { NewsItem("$it", "entry $it") }, state = state, hasMore = more)

    @OptIn(ExperimentalComposeUiApi::class)
    private fun shown(first: NewsChannel, maxItems: Int = 4, body: (show: (NewsChannel) -> Unit) -> Unit) {
        val channel = mutableStateOf(first)
        val scene = TestScene(320, 300, density = Density(1f)) {
            CompositionLocalProvider(LocalCommandRegistry provides CommandRegistry()) {
                NxThemed(Themes.default, dark = true) { CompactNewsFeed(channel.value, ask = { asked += it }, maxItems = maxItems) }
            }
        }
        var t = 0L
        fun pump() = repeat(20) {
            scene.render(t).close()
            t += FRAME_NANOS
            Thread.sleep(5)
        }
        pump()
        body { next ->
            channel.value = next
            pump()
        }
        scene.close()
    }

    @Test
    fun `a channel is opened once as it comes on show, and the one that replaces it too`() {
        shown(channel("site")) { show ->
            show(channel("site", state = NewsState.Loading))
            show(channel("site", items = 4, state = NewsState.Ready))
            show(channel("pool", items = 4, state = NewsState.Ready))
        }
        assertEquals(listOf<NewsRequest>(NewsRequest.Open("site"), NewsRequest.Open("pool")), asked.toList())
    }

    @Test
    fun `a channel that starts over under a new address is opened again`() {
        shown(channel("feed", items = 4, state = NewsState.Ready, address = "https://a.invalid")) { show ->
            show(channel("feed", address = "https://b.invalid"))
        }
        assertEquals(listOf<NewsRequest>(NewsRequest.Open("feed"), NewsRequest.Open("feed")), asked.toList())
    }

    @Test
    fun `pages are asked for until the count is full, and not past a page that failed`() {
        shown(channel("site", items = 2, state = NewsState.Ready, more = true), maxItems = 6) { show ->
            show(channel("site", items = 4, state = NewsState.Ready, more = true))
            show(channel("site", items = 4, state = NewsState.Failed, more = true))
            show(channel("site", items = 6, state = NewsState.Ready, more = true))
        }
        assertEquals(2, asked.count { it == NewsRequest.More("site") }, "$asked")
    }
}
