package dev.hivens.news.syndication

import dev.hivens.http.HttpClientProvider
import dev.hivens.news.api.NewsAddress
import dev.hivens.news.api.NewsFeed
import dev.hivens.news.api.NewsPage
import dev.hivens.transfer.metadataTimeout
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URI

/**
 * The document at [address] as one page, which is all a syndication document is: the last entries its publisher chose to
 * expose. One GET to the host the person named and to no other, see [SyndicationParser].
 *
 * What goes wrong is told by the host alone: the address of a private feed is the key to it, and a failure is logged.
 */
class SyndicationFeed(
    private val clients: HttpClientProvider,
    override val address: NewsAddress,
) : NewsFeed {

    override suspend fun page(page: Int): NewsPage {
        if (page > 1) return NewsPage(emptyList())
        val from = address.value.value
        // The settings file is edited by hand too, and a `file:` address would turn the news into a reader of the disk.
        val uri = runCatching { URI(from) }.getOrNull()
        val scheme = uri?.scheme?.lowercase()
        require(scheme == "http" || scheme == "https") { "the address of the feed is not an http one" }
        return withContext(Dispatchers.IO) {
            val text = try {
                fetch(from)
            } catch (e: IOException) {
                // The client's own words name the whole address.
                throw IOException("${uri.host} could not be read: ${e.javaClass.simpleName}")
            }
            val items = SyndicationParser.parse(text)
            check(items.isNotEmpty()) { "What ${uri.host} answered has no entries, so it is not a feed" }
            NewsPage(items)
        }
    }

    /**
     * The document, up to [MAX_BYTES], since how much an arbitrary address answers is somebody else's decision. A
     * truncated one parses to the entries that made it in.
     */
    private suspend fun fetch(from: String): String =
        clients.current.prepareGet(from) { metadataTimeout() }.execute { response ->
            check(response.status.isSuccess()) { "The feed answered HTTP ${response.status}" }
            val channel = response.bodyAsChannel()
            val sink = ByteArrayOutputStream()
            val buffer = ByteArray(BUFFER_BYTES)
            while (sink.size() < MAX_BYTES) {
                val read = channel.readAvailable(buffer, 0, buffer.size)
                if (read <= 0) break
                sink.write(buffer, 0, minOf(read, MAX_BYTES - sink.size()))
            }
            sink.toString("UTF-8")
        }

    private companion object {
        const val BUFFER_BYTES = 8 * 1024
        const val MAX_BYTES = 2 * 1024 * 1024
    }
}
