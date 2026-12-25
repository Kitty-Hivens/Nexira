package dev.hivens.auth.smartycraft

import dev.hivens.http.HttpClientProvider
import dev.hivens.news.api.NewsFeed
import dev.hivens.news.api.NewsItem
import dev.hivens.news.api.NewsPage
import dev.hivens.news.api.NewsSource
import dev.hivens.services.LevelServices
import dev.hivens.services.get

/**
 * SmartyCraft's news, a page at a time, as the bridge reads them. Which of their two sources answers a page, the archive
 * or the dashboard, is the bridge's business. An entry opens on their site.
 */
class SmartyCraftNews internal constructor(private val bridge: BridgeClient) : NewsFeed {

    constructor(clientProvider: HttpClientProvider, config: BridgeConfig) : this(BridgeClient(clientProvider, config))

    override suspend fun page(page: Int): NewsPage {
        val answer = bridge.news(page)
        return NewsPage(
            items = answer.entries.map { entry ->
                NewsItem(
                    id = entry.id.toString(),
                    title = entry.title,
                    dateEpochSeconds = entry.postedAt,
                    imageUrl = entry.image,
                    thumbnailUrl = entry.thumbnail,
                    url = "${SmartyCraftSite.BASE}/news${entry.id}",
                )
            },
            hasMore = answer.page < answer.totalPages,
            fallback = answer.fallback,
        )
    }
}

/** The channel of [SmartyCraftNews], which the host offers. */
internal object SmartyCraftNewsSource : NewsSource {
    override val id: String = "smartycraft"
    override val label: String = "smartycraft.news"
    override val rank: Int = 10

    override fun open(services: LevelServices): NewsFeed = services.get<SmartyCraftNews>()
}
