package dev.hivens.news.api

import dev.hivens.module.api.ModuleContribution
import dev.hivens.services.LevelServices
import kotlinx.coroutines.flow.StateFlow
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/**
 * A news channel a module brings. [id] is the channel's id and [label] its name, a key into the module's own words. The
 * first module to bring an id keeps it.
 *
 * Carried like any other contribution: a jar lists it as a service under this interface's name, and a module compiled
 * into the launcher lists it among its contributions.
 */
interface NewsSource : ModuleContribution {
    val order: NewsOrder get() = NewsOrder.Newest

    /** Where the channel stands among the others, the lowest first. One that says nothing stands after those that do. */
    val rank: Int get() = Int.MAX_VALUE

    /** How long what is loaded counts as recent, see [NewsRequest.Open]. */
    val recentFor: Duration get() = 10.minutes

    /**
     * What reads the channel, made once for the app out of what the module itself sees in [services]. It asks the network
     * for nothing: a channel nobody opens costs nothing.
     */
    fun open(services: LevelServices): NewsFeed
}

/** What a [NewsSource] opens. */
interface NewsFeed {
    /** The address the channel reads, for one the person points somewhere, or null. */
    val address: NewsAddress? get() = null

    /** The [page] counted from 1, off the event thread. Throws when it cannot be read, which the log says. */
    suspend fun page(page: Int): NewsPage
}

/** An address the person gives a channel, kept by the module that brings it. A new one starts the channel over. */
interface NewsAddress {
    /** Empty while there is none. */
    val value: StateFlow<String>

    fun set(address: String)
}

/** One page of a channel, newest first. [fallback] as in [NewsChannel.fallback]. */
data class NewsPage(
    val items: List<NewsItem>,
    val hasMore: Boolean = false,
    val fallback: Boolean = false,
)
