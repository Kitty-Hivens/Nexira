package dev.hivens.news.api

import kotlinx.serialization.Serializable

/** The news channels, one feed each. [baseUrl] resolves the pictures of the upstream feed. */
class NewsChannels(
    val upstream: NewsFeed,
    val curated: NewsFeed,
    val custom: NewsFeed,
    val baseUrl: String,
) {
    fun of(channel: NewsChannel): NewsFeed = when (channel) {
        NewsChannel.Upstream -> upstream
        NewsChannel.Curated -> curated
        NewsChannel.Custom -> custom
    }
}

/**
 * A news channel.
 *
 * - [Upstream]: the service's site. Entries open there.
 * - [Curated]: lines shipped with the launcher. Works without configuration.
 * - [Custom]: an RSS or Atom address set in settings ([NewsFeed.configured]).
 *
 * [Curated] and [Custom] use a restricted [NewsPolicy]: rows do not open, only text is fetched, and a random sample is
 * shown.
 */
@Serializable
enum class NewsChannel { Upstream, Curated, Custom }

/** A news feed, read one page at a time. */
interface NewsFeed {
    val policy: NewsPolicy get() = NewsPolicy()

    /** False for a custom channel without an address, which is not the same as an empty feed. */
    val configured: Boolean get() = true

    /**
     * The 1-based [page], newest first. An unreachable or unreadable source returns an empty page and does not throw.
     * [forceRefresh] bypasses the cache.
     */
    suspend fun page(page: Int, forceRefresh: Boolean = false): NewsPage
}

/** One page of a feed, newest first. [fallback] is true when the page comes from a fallback source, not the real feed. */
data class NewsPage(
    val items: List<NewsItem> = emptyList(),
    val page: Int = 1,
    val totalPages: Int = 1,
    val fallback: Boolean = false,
) {
    val hasMore: Boolean get() = page < totalPages
}

/**
 * One feed entry. [dateEpochSeconds] is 0 when the source has no usable date. [imageUrl] is the full-size image,
 * [thumbnailUrl] the site's thumbnail or null.
 */
data class NewsItem(
    val id: Int = 0,
    val title: String = "",
    val views: Int = 0,
    val dateEpochSeconds: Long = 0,
    val imageUrl: String? = null,
    val thumbnailUrl: String? = null,
)

/** What a surface may do with a channel's entries. The feed sets it, not the surface. [opensSource] false makes rows plain text. */
data class NewsPolicy(
    val opensSource: Boolean = true,
    val order: NewsOrder = NewsOrder.Feed,
)

enum class NewsOrder {
    /** Newest first. */
    Feed,

    /** A few random entries from those loaded, drawn again each time the surface opens. */
    Sample,
}
