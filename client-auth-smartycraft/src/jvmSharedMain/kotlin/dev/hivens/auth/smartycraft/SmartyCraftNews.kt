package dev.hivens.auth.smartycraft

import dev.hivens.cache.Cache
import dev.hivens.cache.PassthroughCache
import dev.hivens.cache.read
import dev.hivens.core.api.interfaces.INewsFeed
import dev.hivens.core.data.NewsItem
import dev.hivens.core.data.NewsPage
import dev.hivens.http.HttpClientProvider
import kotlinx.coroutines.CancellationException
import org.slf4j.LoggerFactory

/**
 * SmartyCraft's news, a page at a time, as the bridge reads them.
 *
 * What this replaces is worth saying, because it is most of why the bridge exists at all: the
 * launcher used to fetch a page of their site and scan its markup for the archive, with the
 * dashboard's three entries as a floor underneath. A player whose provider does not route to
 * SmartyCraft got neither, so the one thing they could see was an empty rail.
 *
 * Which source answers a page, their archive or their dashboard, is the bridge's business. What
 * arrives here is a page, and the pictures in it are addresses this machine can actually fetch.
 */
class SmartyCraftNews internal constructor(
    private val bridge: BridgeClient,
    private val cache: Cache<NewsPage> = PassthroughCache(),
) : INewsFeed {

    constructor(
        clientProvider: HttpClientProvider,
        config: BridgeConfig,
        cache: Cache<NewsPage> = PassthroughCache(),
    ) : this(BridgeClient(clientProvider, config), cache)

    private val log = LoggerFactory.getLogger("SmartyCraftNews")

    /**
     * A page, or an empty one where it could not be read: the contract says a rail that cannot load
     * its feed shows its empty state rather than taking the surface down.
     *
     * A cancellation is re-thrown rather than reported as a failed read. Caught and turned into an
     * empty page it would be indistinguishable from an outage, and the cache would then hand that
     * nothing to everybody waiting on the page this coroutine was fetching for them.
     */
    override suspend fun page(page: Int, forceRefresh: Boolean): NewsPage {
        val index = page.coerceAtLeast(1)
        return cache.read("page:$index", forceRefresh) {
            try {
                bridge.news(index).let { answer ->
                    NewsPage(
                        items = answer.entries.map { entry ->
                            NewsItem(
                                id = entry.id,
                                title = entry.title,
                                views = entry.views,
                                dateEpochSeconds = entry.postedAt,
                                imageUrl = entry.image,
                                thumbnailUrl = entry.thumbnail,
                            )
                        },
                        page = answer.page,
                        totalPages = answer.totalPages,
                        fallback = answer.fallback,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.warn("News page {} could not be read", index, e)
                NewsPage(page = index, totalPages = index)
            }
        }
    }
}
