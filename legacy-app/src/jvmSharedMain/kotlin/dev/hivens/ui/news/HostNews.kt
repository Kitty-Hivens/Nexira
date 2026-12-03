package dev.hivens.ui.news

import dev.hivens.core.api.interfaces.INewsFeed
import dev.hivens.core.data.NewsOrder as CoreOrder
import dev.hivens.core.data.NewsPage as CorePage
import dev.hivens.launcher.news.CuratedNewsFeed
import dev.hivens.launcher.news.SyndicationNewsFeed
import dev.hivens.news.api.NewsChannels
import dev.hivens.news.api.NewsFeed
import dev.hivens.news.api.NewsItem
import dev.hivens.news.api.NewsOrder
import dev.hivens.news.api.NewsPage
import dev.hivens.news.api.NewsPolicy

/**
 * The news the host answers under the news API: the engine's feeds, upstream's, the curated pool and the reader's own
 * address, each read through as the API's plain values.
 */
internal fun hostNewsChannels(upstream: INewsFeed, curated: CuratedNewsFeed, custom: SyndicationNewsFeed, baseUrl: String): NewsChannels =
    NewsChannels(EngineNewsFeed(upstream), EngineNewsFeed(curated), EngineNewsFeed(custom) { custom.configured }, baseUrl)

/** [engine] as a feed of the API. [configured] is asked each time, since the reader can change the address while it runs. */
internal class EngineNewsFeed(private val engine: INewsFeed, private val isConfigured: () -> Boolean = { true }) : NewsFeed {
    override val policy: NewsPolicy
        get() = engine.policy.let { NewsPolicy(it.opensSource, if (it.order == CoreOrder.Sample) NewsOrder.Sample else NewsOrder.Feed) }

    override val configured: Boolean get() = isConfigured()

    override suspend fun page(page: Int, forceRefresh: Boolean): NewsPage = engine.page(page, forceRefresh).toApi()
}

private fun CorePage.toApi() = NewsPage(
    items = items.map { NewsItem(it.id, it.title, it.views, it.dateEpochSeconds, it.imageUrl, it.thumbnailUrl) },
    page = page,
    totalPages = totalPages,
    fallback = fallback,
)
