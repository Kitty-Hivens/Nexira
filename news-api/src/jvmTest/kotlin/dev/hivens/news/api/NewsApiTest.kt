package dev.hivens.news.api

import dev.hivens.widget.model.ApiVersion
import dev.hivens.widget.model.ScopeLevel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class NewsApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.newsApi")) { "the build did not pass nexira.newsApi" }
        assertEquals(NewsApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `the key carries the id its constant names, at the app level`() {
        assertEquals(NewsKeys.CHANNELS_ID, NewsKeys.Channels.id)
        assertEquals(ScopeLevel.App, NewsKeys.Channels.level)
    }

    @Test
    fun `each channel answers its own feed`() {
        val feeds = List(3) { Empty() }
        val channels = NewsChannels(feeds[0], feeds[1], feeds[2], "https://example.org")
        assertSame(feeds[0], channels.of(NewsChannel.Upstream))
        assertSame(feeds[1], channels.of(NewsChannel.Curated))
        assertSame(feeds[2], channels.of(NewsChannel.Custom))
    }

    @Test
    fun `a page knows whether another follows it`() {
        assertTrue(NewsPage(page = 1, totalPages = 2).hasMore)
        assertFalse(NewsPage(page = 2, totalPages = 2).hasMore)
    }

    private class Empty : NewsFeed {
        override suspend fun page(page: Int, forceRefresh: Boolean) = NewsPage()
    }
}
