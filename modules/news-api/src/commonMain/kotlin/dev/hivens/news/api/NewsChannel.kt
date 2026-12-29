package dev.hivens.news.api

/** A news channel as a surface reads it. */
data class NewsChannel(
    /** Never changes: a widget keeps the person's choice by it. */
    val id: String,
    /** The module that brings the channel, in whose words [label] is looked up. */
    val module: String,
    /** The channel's name, a key into [module]'s words. */
    val label: String,
    val order: NewsOrder = NewsOrder.Newest,
    /** The address the person gave the channel, empty while they gave none. Null for a channel that takes no address. */
    val address: String? = null,
    /** What is loaded, newest first, each id once. */
    val items: List<NewsItem> = emptyList(),
    val state: NewsState = NewsState.Unread,
    /** Whether a page follows what is loaded. */
    val hasMore: Boolean = false,
    /** Whether [items] are what a fallback answered, a few entries and not the channel itself. */
    val fallback: Boolean = false,
) {
    /** False for a channel that waits for an address, which is not the same as an empty one. */
    val configured: Boolean get() = address?.isBlank() != true
}

enum class NewsState {
    /** Nobody asked for the channel yet, or its address changed since. */
    Unread,

    /** A page is on its way. */
    Loading,

    Ready,

    /** The last page asked for could not be read. What was loaded before it stays in [NewsChannel.items]. */
    Failed,
}

/** How a surface with room for a few entries picks them. */
enum class NewsOrder {
    /** The newest. */
    Newest,

    /** Any, drawn again each time the surface opens. For a channel whose entries do not age. */
    Sample,
}

/**
 * One entry. [url] is where it is read in full, or null for an entry that opens nowhere. [dateEpochSeconds] is 0 when the
 * channel has no usable date. [imageUrl] is the full-size picture and [thumbnailUrl] the small one beside it.
 */
data class NewsItem(
    /** Unique within the channel, and the same each time the entry is read. */
    val id: String,
    val title: String,
    val dateEpochSeconds: Long = 0,
    val imageUrl: String? = null,
    val thumbnailUrl: String? = null,
    val url: String? = null,
    /** What it says in a line or two, plain text, or null. */
    val text: String? = null,
    /** The id of the installed pack the entry is about, whose page a surface opens rather than [url], or null. */
    val packId: String? = null,
)
