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
        assertEquals(3, page.page)
        assertEquals(45, page.totalPages)
        assertFalse(page.fallback)
        val entry = page.items.single()
        assertEquals(482, entry.id)
        assertEquals("Entry", entry.title)
        assertEquals(10, entry.views)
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
    fun `a page below one is still the first page`() = runTest {
        news(body = """{"page":1,"totalPages":1,"entries":[]}""").page(0)
        assertTrue(askedFor!!.endsWith("page=1"), askedFor!!)
    }

    @Test
    fun `a page that could not be read is empty rather than thrown`() = runTest {
        // The contract is explicit about it: a rail that cannot load its feed shows its empty state
        // rather than taking the surface down with it.
        val page = news(HttpStatusCode.ServiceUnavailable, """{"state":"upstream-unreadable","detail":"the news"}""")
            .page(2)
        assertTrue(page.items.isEmpty())
        assertEquals(2, page.page)
        assertFalse(page.hasMore, "and it does not claim there is more to ask for")
    }
}
