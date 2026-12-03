package dev.hivens.news.api

import kotlinx.serialization.Serializable

/**
 * The news the launcher can show, each channel its own feed, and the address upstream's pictures are resolved against.
 */
class NewsChannels(
    val upstream: NewsFeed,
    val curated: NewsFeed,
    val custom: NewsFeed,
    val baseUrl: String,
) {
    /** The feed of [channel]. */
    fun of(channel: NewsChannel): NewsFeed = when (channel) {
        NewsChannel.Upstream -> upstream
        NewsChannel.Curated -> curated
        NewsChannel.Custom -> custom
    }
}

/**
 * A news channel.
 *
 * [Upstream] is the launcher's own: a site it is a client of, whose entries open there. The other two are channels the
 * launcher makes no claim about, so both carry the same narrow policy, rows that open nowhere, nothing but their text
 * fetched, and a handful drawn at random rather than a fixed newest-first order (see [NewsPolicy]).
 *
 * [Curated] is a pool of lines that ships with the launcher, so it works with nothing configured. [Custom] is an RSS or
 * Atom address the reader put in settings, which is the one that needs configuring ([NewsFeed.configured]).
 */
@Serializable
enum class NewsChannel { Upstream, Curated, Custom }

/**
 * A news feed, read a page at a time: the source is an archive rather than a headline, and a page is fetched when
 * something needs it.
 */
interface NewsFeed {
    /** What a surface may do with this channel's entries. */
    val policy: NewsPolicy get() = NewsPolicy()

    /** Whether the channel was pointed anywhere. False for a custom channel with no address, which is not an empty feed. */
    val configured: Boolean get() = true

    /**
     * News [page], 1-based, newest first. An unreachable or unreadable source answers an empty page rather than
     * throwing. [forceRefresh] goes past whatever the feed caches, for a reload the person asked for.
     */
    suspend fun page(page: Int, forceRefresh: Boolean = false): NewsPage
}

/** One page of a feed, newest first, with the source's own paging. */
data class NewsPage(
    val items: List<NewsItem> = emptyList(),
    val page: Int = 1,
    val totalPages: Int = 1,
    /** What a source could still answer after the real one could not be read: a floor rather than the feed. */
    val fallback: Boolean = false,
) {
    /** True when a further page exists to ask for. */
    val hasMore: Boolean get() = page < totalPages
}

/** One entry of a feed. [dateEpochSeconds] is 0 when the source sent nothing usable, which reads as no date. */
data class NewsItem(
    val id: Int = 0,
    val title: String = "",
    val views: Int = 0,
    val dateEpochSeconds: Long = 0,
    /** The entry's image at the size the site publishes it. */
    val imageUrl: String? = null,
    /** The same image as the thumbnail the site keeps beside it, null where it keeps none. */
    val thumbnailUrl: String? = null,
)

/** What a surface may do with a channel's entries, carried by the feed so no surface can be set to open what should not be. */
data class NewsPolicy(
    /** Whether a row may be opened at its source. False makes the rows inert text. */
    val opensSource: Boolean = true,
    val order: NewsOrder = NewsOrder.Feed,
)

/** In what order a surface presents a channel's entries. */
enum class NewsOrder {
    /** Newest first, the way the source published them. */
    Feed,

    /** A handful drawn at random out of everything loaded, drawn again each time the surface opens. */
    Sample,
}
