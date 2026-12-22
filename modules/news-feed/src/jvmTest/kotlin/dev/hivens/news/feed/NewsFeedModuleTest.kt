package dev.hivens.news.feed

import dev.hivens.ui.nx.NxUi
import dev.hivens.widget.api.widgets
import dev.hivens.news.api.NewsApi
import dev.hivens.widget.model.WidgetKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** What the module brings: the news feed for a rail, over the news API, and its words. */
class NewsFeedModuleTest {

    private val feed = WidgetKind("appshell.rightrail.compactnews")

    @Test
    fun `the module brings the feed for a rail, which reads the channels`() {
        assertEquals(setOf(feed), NewsFeedModule.widgets.all().keys)
        val widget = assertNotNull(NewsFeedModule.widgets[feed])
        assertEquals(listOf("news.channels"), widget.needs)
        assertEquals(setOf(NewsApi.ID, NxUi.ID), NewsFeedModule.requires.keys)
    }

    @Test
    fun `the feed and what it says are named in every language the module ships`() {
        val keys = listOf(NewsFeedModule.name, "widget.${feed.value}", "widget.${feed.value}.channel", "newsTitle", "newsEmpty", "updateRetry")
        listOf("en", "ru", "de", "ja").forEach { tag ->
            val words = NewsFeedModule.strings.tables.getValue(tag)
            keys.forEach { assertTrue(words[it].orEmpty().isNotBlank(), "$it in $tag") }
        }
    }
}
