package dev.hivens.launcher.news

import dev.hivens.core.api.HttpClientProvider
import dev.hivens.core.api.interfaces.INewsFeed
import dev.hivens.core.cache.Cache
import dev.hivens.core.cache.PassthroughCache
import dev.hivens.core.cache.read
import dev.hivens.core.data.NewsItem
import dev.hivens.core.data.NewsPage
import dev.hivens.launcher.network.ServerProtocolConfig
import dev.hivens.core.net.metadataTimeout
import io.ktor.client.call.body
import io.ktor.client.request.get
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory

/**
 * The SmartyCraft news archive, read from the site's own paginated index.
 *
 * The launcher used to show the three entries the dashboard payload carries, so
 * a widget asked for twenty got three; the site paginates the same news ten to a
 * page and keeps the archive, which is where the rest of the feed comes from.
 * Pages are fetched on demand -- one when the rail opens, the next when the
 * reader reaches the end of what is loaded -- so the archive costs nothing until
 * somebody actually walks it.
 *
 * Requests go through the SmartyCraft channel ([HttpClientProvider]'s default,
 * SSL-bypass aware), the same one the dashboard and login use: it is the same
 * host, and a certificate the user has already accepted for it should not have
 * to be accepted again per feature.
 *
 * The dashboard's three stay as the floor. When the site cannot be read at all
 * -- offline, or markup that moved -- the first page falls back to them, so the
 * rail keeps showing what the launcher has always shown instead of going blank.
 */
class SmartyCraftNewsFeed(
    private val clientProvider: HttpClientProvider,
    private val config: ServerProtocolConfig,
    /**
     * The three entries the dashboard payload carries, as the floor below the
     * archive. A function rather than the service that answers it: the feed
     * needs the news and nothing else out of that call, and the caching of it
     * is the wiring's business.
     */
    private val dashboardNews: suspend () -> List<NewsItem>,
    private val cache: Cache<NewsPage> = PassthroughCache(),
) : INewsFeed {

    private val log = LoggerFactory.getLogger(SmartyCraftNewsFeed::class.java)

    override suspend fun page(page: Int, forceRefresh: Boolean): NewsPage {
        val index = page.coerceAtLeast(1)
        val fetched = cache.read("page:$index", forceRefresh) { load(index) }
        if (fetched.items.isNotEmpty()) return fetched
        // Nothing to show and nothing more to ask for: a page past the end of the
        // archive is empty on purpose, and one that failed is empty by accident.
        // Only the first page has somewhere else to look.
        return if (index == 1) dashboardFloor() else fetched
    }

    /**
     * Off the caller's thread: the caller is a composition effect, so the body
     * read and the scan over a page of markup would otherwise run on the UI
     * thread -- and they are started by the scroll that needs it to stay free.
     *
     * A cancellation is re-thrown rather than reported as a failed read. Caught
     * and turned into an empty page it would be indistinguishable from an
     * outage: the caller would write that emptiness over live state on its way
     * out, and the cache would hand the same nothing to everyone waiting on the
     * page this coroutine was fetching for them.
     */
    private suspend fun load(index: Int): NewsPage = withContext(Dispatchers.IO) {
        val url = "${config.baseUrl.trimEnd('/')}/index_page$index"
        runCatching {
            val html: String = clientProvider.current.get(url) { metadataTimeout() }.body()
            SmartyNewsParser.parse(html, config.baseUrl, index).also {
                if (it.items.isEmpty()) {
                    log.warn("News page {} parsed to nothing -- upstream markup may have moved", index)
                }
            }
        }.onFailure {
            if (it is CancellationException) throw it
            log.warn("News page {} could not be read", index, it)
        }.getOrDefault(NewsPage(page = index, totalPages = index))
    }

    /**
     * The dashboard's own news, as one page with nothing after it, marked as the
     * floor it is. It is the same three entries the launcher read before the
     * archive was reachable -- and a surface told only that the page is complete
     * would settle for them.
     */
    private suspend fun dashboardFloor(): NewsPage =
        runCatching { dashboardNews() }
            .onFailure {
                if (it is CancellationException) throw it
                log.warn("News fallback to the dashboard failed", it)
            }
            .getOrDefault(emptyList())
            .let { NewsPage(items = it, page = 1, totalPages = 1, fallback = true) }
}
