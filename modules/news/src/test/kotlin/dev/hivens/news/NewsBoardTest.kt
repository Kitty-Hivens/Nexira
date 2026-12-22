package dev.hivens.news

import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.TakenContribution
import dev.hivens.news.api.NewsAddress
import dev.hivens.news.api.NewsChannel
import dev.hivens.news.api.NewsFeed
import dev.hivens.news.api.NewsItem
import dev.hivens.news.api.NewsPage
import dev.hivens.news.api.NewsRequest
import dev.hivens.news.api.NewsSource
import dev.hivens.news.api.NewsState
import dev.hivens.services.LevelServices
import dev.hivens.test.TestClock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

/** What is loaded of each channel, when it is loaded again, and what is left of it when that fails. */
@OptIn(ExperimentalCoroutinesApi::class)
class NewsBoardTest {

    private class Source(
        override val id: String,
        override val label: String = "$id.name",
        private val address: NewsAddress? = null,
        val page: suspend (Int) -> NewsPage = { entries("$id-$it") },
    ) : NewsSource {
        val asked = mutableListOf<Int>()
        var opened = 0

        override fun open(services: LevelServices): NewsFeed {
            opened++
            return object : NewsFeed {
                override val address: NewsAddress? = this@Source.address
                override suspend fun page(page: Int): NewsPage {
                    asked += page
                    return this@Source.page(page)
                }
            }
        }
    }

    private class Address(first: String) : NewsAddress {
        override val value = MutableStateFlow(first)
        override fun set(address: String) {
            value.value = address
        }
    }

    private val clock = TestClock()
    private val taken = MutableStateFlow<List<TakenContribution<ModuleContribution>>>(emptyList())

    private fun bring(vararg sources: NewsSource) {
        taken.value = sources.map { TakenContribution("m.${it.id}", it) }
    }

    private fun TestScope.board() = NewsBoard(taken, backgroundScope, clock).also { runCurrent() }

    private fun TestScope.ask(board: NewsBoard, request: NewsRequest) {
        board.ask(request)
        runCurrent()
    }

    private val NewsBoard.only: NewsChannel get() = channels.value.single()

    private val NewsChannel.ids: List<String> get() = items.map { it.id }

    @Test
    fun `every channel is listed under its module's words, and none is read before somebody asks`() = runTest {
        val site = Source("site")
        val pool = Source("pool")
        bring(site, pool)
        val board = board()
        assertEquals(listOf("site" to "m.site", "pool" to "m.pool"), board.channels.value.map { it.id to it.module })
        assertTrue(board.channels.value.all { it.state == NewsState.Unread })
        assertEquals(emptyList(), site.asked + pool.asked)
    }

    @Test
    fun `a channel is opened on its first page, and again only once that is old`() = runTest {
        val site = Source("site")
        bring(site)
        val board = board()
        ask(board, NewsRequest.Open("site"))
        ask(board, NewsRequest.Open("site"))
        assertEquals(listOf(1), site.asked)
        assertEquals(NewsState.Ready, board.only.state)

        clock.advance(11.minutes.inWholeMilliseconds)
        ask(board, NewsRequest.Open("site"))
        ask(board, NewsRequest.Reload("site"))
        assertEquals(listOf(1, 1, 1), site.asked)
    }

    @Test
    fun `pages follow one another, an entry pushed onto the next page is one entry, and a page with nothing new ends the walk`() = runTest {
        val site = Source("site") { page ->
            when (page) {
                1 -> entries("a", "b", more = true)
                2 -> entries("b", "c", more = true)
                else -> entries("c", more = true)
            }
        }
        bring(site)
        val board = board()
        ask(board, NewsRequest.Open("site"))
        ask(board, NewsRequest.More("site"))
        assertEquals(listOf("a", "b", "c"), board.only.ids)
        assertTrue(board.only.hasMore)
        repeat(3) { ask(board, NewsRequest.More("site")) }
        assertFalse(board.only.hasMore)
        assertEquals(listOf(1, 2, 3), site.asked)
    }

    @Test
    fun `two surfaces asking at once read a page once`() = runTest {
        val answer = CompletableDeferred<NewsPage>()
        val site = Source("site") { answer.await() }
        bring(site)
        val board = board()
        ask(board, NewsRequest.Open("site"))
        ask(board, NewsRequest.Open("site"))
        assertEquals(NewsState.Loading, board.only.state)
        answer.complete(entries("a"))
        runCurrent()
        assertEquals(listOf(1), site.asked)
        assertEquals(listOf("a"), board.only.ids)
    }

    @Test
    fun `a page that fails leaves what is loaded, and the same page can be asked for again`() = runTest {
        var down = false
        val site = Source("site") { page -> if (down) error("no network") else entries("p$page", more = true) }
        bring(site)
        val board = board()
        ask(board, NewsRequest.Open("site"))
        down = true
        ask(board, NewsRequest.More("site"))
        assertEquals(NewsState.Failed, board.only.state)
        assertEquals(listOf("p1"), board.only.ids)
        down = false
        ask(board, NewsRequest.More("site"))
        assertEquals(listOf("p1", "p2"), board.only.ids)
    }

    @Test
    fun `a fallback is asked over again the next time the channel is opened`() = runTest {
        var back = false
        val site = Source("site") { if (back) entries("archive") else entries("three").copy(fallback = true) }
        bring(site)
        val board = board()
        ask(board, NewsRequest.Open("site"))
        assertTrue(board.only.fallback)
        back = true
        ask(board, NewsRequest.Open("site"))
        assertEquals(listOf("archive"), board.only.ids)
        assertFalse(board.only.fallback)
    }

    @Test
    fun `a channel with no address is not read, and a new address starts it over`() = runTest {
        val address = Address("")
        val feed = Source("feed", address = address) { entries(address.value.value) }
        bring(feed)
        val board = board()
        ask(board, NewsRequest.Open("feed"))
        assertFalse(board.only.configured)
        assertEquals(emptyList(), feed.asked)

        ask(board, NewsRequest.SetAddress("feed", " https://a.invalid "))
        assertEquals("https://a.invalid", board.only.address)
        ask(board, NewsRequest.Open("feed"))
        ask(board, NewsRequest.SetAddress("feed", "https://b.invalid"))
        assertEquals(NewsState.Unread, board.only.state)
        assertEquals(emptyList(), board.only.ids, "nothing of the old address stays under the new one")
        ask(board, NewsRequest.Open("feed"))
        assertEquals(listOf("https://b.invalid"), board.only.ids)
    }

    @Test
    fun `a channel leaves with its module, starts over with it, and one that stays is not touched`() = runTest {
        val site = Source("site")
        val pool = Source("pool")
        bring(site, pool)
        val board = board()
        ask(board, NewsRequest.Open("site"))
        ask(board, NewsRequest.Open("pool"))
        bring(site)
        runCurrent()
        assertEquals(listOf("site-1"), board.only.ids)
        assertEquals(1, site.opened)

        bring(Source("site"))
        runCurrent()
        assertEquals(NewsState.Unread, board.only.state)
        ask(board, NewsRequest.Open("pool"))
    }

    @Test
    fun `a source that cannot be opened, and a second one of the same id, leave the others alone`() = runTest {
        val broken = object : NewsSource {
            override val id = "broken"
            override val label = id
            override fun open(services: LevelServices): NewsFeed = throw NoClassDefFoundError("another launcher's")
        }
        val site = Source("site")
        val again = Source("site", label = "impostor")
        bring(broken, site, again)
        assertEquals(listOf("site.name"), board().channels.value.map { it.label })
        assertEquals(0, again.opened)
    }

    private companion object {
        fun entries(vararg ids: String, more: Boolean = false) = NewsPage(ids.map { NewsItem(it, it) }, hasMore = more)
    }
}
