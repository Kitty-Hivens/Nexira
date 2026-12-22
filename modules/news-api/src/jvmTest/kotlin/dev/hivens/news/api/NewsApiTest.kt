package dev.hivens.news.api

import dev.hivens.module.ApiVersion
import dev.hivens.services.ScopeLevel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NewsApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.newsApi")) { "the build did not pass nexira.newsApi" }
        assertEquals(NewsApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `every key carries the id its constant names, at the app level`() {
        assertEquals(NewsKeys.CHANNELS_ID, NewsKeys.Channels.id)
        assertEquals(NewsKeys.ASK_ID, NewsKeys.Ask.id)
        listOf(NewsKeys.Channels.level, NewsKeys.Ask.level).forEach { assertEquals(ScopeLevel.App, it) }
    }

    @Test
    fun `only a channel that takes an address and has none waits for one`() {
        fun channel(address: String?) = NewsChannel("one", "test", "one.name", address = address)
        assertTrue(channel(null).configured)
        assertFalse(channel("").configured)
        assertTrue(channel("https://example.invalid/rss").configured)
    }
}
