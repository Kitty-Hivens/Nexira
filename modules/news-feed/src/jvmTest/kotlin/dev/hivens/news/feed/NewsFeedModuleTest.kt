package dev.hivens.news.feed

import dev.hivens.ui.layers.UiLayersApi
import dev.hivens.ui.nx.NxUi
import dev.hivens.widget.api.widgets
import dev.hivens.news.api.NewsApi
import dev.hivens.news.api.NewsChannel
import dev.hivens.news.api.NewsItem
import dev.hivens.pack.page.api.PackPage
import dev.hivens.pages.api.Show
import dev.hivens.widget.model.WidgetKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What the module brings: the news feed for a rail, over the news API, and its words. */
class NewsFeedModuleTest {

    private val feed = WidgetKind("appshell.rightrail.compactnews")

    @Test
    fun `the module brings the feed for a rail, which reads the channels`() {
        assertEquals(setOf(feed), NewsFeedModule.widgets.all().keys)
        val widget = assertNotNull(NewsFeedModule.widgets[feed])
        assertEquals(listOf("news.channels", "news.ask"), widget.needs)
        assertEquals(setOf(NewsApi.ID, NxUi.ID, UiLayersApi.ID), NewsFeedModule.requires.keys)
    }

    @Test
    fun `an entry about a pack opens its page, another its address, and one with neither nothing`() {
        val opened = ArrayList<Any>()
        val url = { address: String -> val _ = opened.add(address) }
        val show = { page: Show -> val _ = opened.add(page) }
        val both = NewsItem("1", "a build came", url = "https://example.invalid", packId = "p")
        both.opener(url, show)?.invoke()
        both.opener(url, show = null)?.invoke()
        NewsItem("2", "an article", url = "https://example.invalid").opener(url, show)?.invoke()
        assertEquals(listOf<Any>(PackPage.show("p"), "https://example.invalid", "https://example.invalid"), opened)
        assertNull(NewsItem("3", "a line").opener(url, show))
        assertNull(NewsItem("4", "a build came", packId = "p").opener(url, show = null))
    }

    @Test
    fun `the feed and what it says are named in every language the module ships`() {
        val keys = listOf(NewsFeedModule.name, "widget.${feed.value}", "newsPickChannel", "newsEmpty", "newsFailed", "newsAltNoAddress", "newsNoMatch", "updateRetry")
        listOf("en", "ru", "de", "ja").forEach { tag ->
            val words = NewsFeedModule.strings.tables.getValue(tag)
            keys.forEach { assertTrue(words[it].orEmpty().isNotBlank(), "$it in $tag") }
        }
    }

    @Test
    fun `an arrangement saved before the channels were modules opens on the channel it named`() {
        val channels = listOf("smartycraft", "curated", "syndication").map { NewsChannel(it, "m.$it", "$it.name") }
        assertEquals("curated", channels.shown("", "Curated")?.id)
        assertEquals("syndication", channels.shown("", "Custom")?.id)
        assertEquals("curated", channels.shown("curated", "Upstream")?.id, "what the person picked on the widget goes first")
        assertEquals("smartycraft", channels.shown("", "")?.id)
        assertEquals("curated", channels.drop(1).shown("gone", "Upstream")?.id, "a channel no module brings gives way to the first there is")
        assertNull(emptyList<NewsChannel>().shown("curated"))
    }
}
