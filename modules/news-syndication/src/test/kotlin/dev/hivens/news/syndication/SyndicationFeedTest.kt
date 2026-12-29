package dev.hivens.news.syndication

import dev.hivens.http.HttpClientProvider
import dev.hivens.news.api.NewsAddress
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull

/** One request, to the address the person named and only to an http one, and the address moved out of the launcher's file. */
class SyndicationFeedTest {

    private val asked = mutableListOf<String>()

    private fun feed(address: String, status: HttpStatusCode = HttpStatusCode.OK, body: String = RSS): SyndicationFeed {
        val engine = MockEngine { request ->
            asked += request.url.toString()
            if (status == HttpStatusCode.RequestTimeout) throw HttpRequestTimeoutException(request.url.toString(), 1L)
            respond(body, status)
        }
        val named = object : NewsAddress {
            override val value = MutableStateFlow(address)
            override fun set(address: String) = Unit
        }
        return SyndicationFeed(HttpClientProvider { HttpClient(engine) }, named)
    }

    @Test
    fun `the whole feed is one page and one request`() = runTest {
        val feed = feed("https://example.invalid/rss")
        assertEquals(listOf("Headline"), feed.page(1).items.map { it.title })
        assertEquals(emptyList(), feed.page(2).items)
        assertEquals(listOf("https://example.invalid/rss"), asked)
    }

    @Test
    fun `an address that is not an http one is refused without a request`() = runTest {
        listOf("file:///etc/passwd", "jar:file:/x.jar!/y", "example.invalid/rss", "not an address").forEach { address ->
            assertFailsWith<IllegalArgumentException>(address) { feed(address).page(1) }
        }
        assertEquals(emptyList(), asked)
    }

    @Test
    fun `an answer that is no feed is a failure and not an empty channel`() = runTest {
        assertFailsWith<IllegalStateException> { feed("https://example.invalid/", body = "<html><body>hello</body></html>").page(1) }
        assertFailsWith<IllegalStateException> { feed("https://example.invalid/", status = HttpStatusCode.NotFound).page(1) }
    }

    @Test
    fun `a failure does not tell the address, which is the key of a private feed`() = runTest {
        val address = "https://example.invalid/rss?token=SECRET"
        listOf(HttpStatusCode.NotFound to RSS, HttpStatusCode.OK to "<html/>", HttpStatusCode.RequestTimeout to RSS).forEach { (status, body) ->
            val failure = assertFails { feed(address, status, body).page(1) }
            assertFalse("SECRET" in failure.stackTraceToString(), failure.stackTraceToString())
        }
    }

    @Test
    fun `the address is carried over from the launcher's settings, and written back for a build that reads it there`() {
        fun former(text: String) = SyndicationSettingsDomain.imported(Json.parseToJsonElement(text).jsonObject, current = null)
        assertEquals(SyndicationSettings("https://example.invalid/rss"), former("""{"altNewsFeedUrl":" https://example.invalid/rss "}"""))
        assertEquals(SyndicationSettings(), former("""{"altNewsFeedUrl":null}"""))
        assertNull(former("""{"locale":"de"}"""))
        assertEquals(mapOf("altNewsFeedUrl" to JsonPrimitive("https://a.invalid")), SyndicationSettingsDomain.mirrored(SyndicationSettings("https://a.invalid")))
        assertEquals(mapOf("altNewsFeedUrl" to JsonNull), SyndicationSettingsDomain.mirrored(SyndicationSettings()))
    }

    private companion object {
        const val RSS = "<rss version=\"2.0\"><channel><item><title>Headline</title><guid>1</guid></item></channel></rss>"
    }
}
