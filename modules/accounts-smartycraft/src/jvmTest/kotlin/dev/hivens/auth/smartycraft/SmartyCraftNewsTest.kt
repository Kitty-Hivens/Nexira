package dev.hivens.auth.smartycraft

import dev.hivens.http.HttpClientProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The news as the launcher reads them now: a page asked for and a page answered. Which of their two
 * sources the bridge read, their archive or their dashboard, is not this module's business and is
 * tested where that reading happens.
 */
class SmartyCraftNewsTest {

    private var askedFor: String? = null

    private fun news(status: HttpStatusCode = HttpStatusCode.OK, body: String): SmartyCraftNews {
        val engine = MockEngine { request ->
            askedFor = request.url.toString()
            respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        return SmartyCraftNews(BridgeClient(HttpClientProvider { HttpClient(engine) }, BridgeConfig()))
    }

    @Test
    fun `a page is asked for by number and read whole`() = runTest {
        val page = news(
            body = """
                {"page":3,"totalPages":45,"fallback":false,"entries":[
                  {"id":482,"title":"Entry","views":10,"postedAt":1785532500,
                   "image":"https://bridge/images/news/n482.jpg",
                   "thumbnail":"https://bridge/images/news/mini/n482.jpg"}]}
            """.trimIndent(),
        ).page(3)

        assertTrue(askedFor!!.endsWith("/v1/news?page=3"), "the page is asked for by number: $askedFor")
        assertTrue(page.hasMore)
        assertFalse(page.fallback)
        val entry = page.items.single()
        assertEquals("482", entry.id)
        assertEquals("https://www.smartycraft.ru/news482", entry.url, "an entry opens on their site")
        assertEquals("Entry", entry.title)
        assertEquals(1785532500, entry.dateEpochSeconds)
        assertEquals("https://bridge/images/news/n482.jpg", entry.imageUrl)
        assertEquals("https://bridge/images/news/mini/n482.jpg", entry.thumbnailUrl)
    }

    @Test
    fun `a floor says it is one, so a surface can offer a reload instead of taking it for the archive`() = runTest {
        val page = news(body = """{"page":1,"totalPages":1,"fallback":true,"entries":[]}""").page(1)
        assertTrue(page.fallback)
    }

    @Test
    fun `the last page has none after it`() = runTest {
        assertFalse(news(body = """{"page":45,"totalPages":45,"entries":[]}""").page(45).hasMore)
    }

    @Test
    fun `a page that could not be read is thrown, for whoever keeps the channel to say`() = runTest {
        assertFailsWith<UpstreamUnreadableException> {
            news(HttpStatusCode.ServiceUnavailable, """{"state":"upstream-unreadable","detail":"the news"}""").page(2)
        }
    }
}
