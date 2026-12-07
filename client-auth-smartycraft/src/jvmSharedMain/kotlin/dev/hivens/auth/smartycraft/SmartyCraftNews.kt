package dev.hivens.auth.smartycraft

import dev.hivens.core.data.NewsItem
import dev.hivens.http.HttpClientProvider

/**
 * The news SmartyCraft puts on its dashboard, as the launcher's own entries.
 *
 * It is the floor under the news archive rather than the archive itself: the dashboard carries three
 * entries, which is why a widget asking for twenty once showed three. What reads a page of the site
 * for the rest of them is the engine's, and this is what it falls back to.
 *
 * It carries no identity, which is what makes it the one call here that anybody's answer can be and
 * that the bridge can keep for everybody at once.
 */
class SmartyCraftNews internal constructor(
    private val bridge: BridgeClient,
) {
    constructor(clientProvider: HttpClientProvider, config: BridgeConfig) :
        this(BridgeClient(clientProvider, config))

    suspend fun entries(): List<NewsItem> = bridge.news().map {
        NewsItem(
            id = it.id,
            title = it.title,
            views = it.views,
            dateEpochSeconds = it.postedAt,
            imageUrl = it.image,
            thumbnailUrl = it.thumbnail,
        )
    }
}
