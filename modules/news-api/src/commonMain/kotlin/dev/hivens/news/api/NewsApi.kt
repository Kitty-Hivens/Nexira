package dev.hivens.news.api

import dev.hivens.module.ApiVersion
import dev.hivens.scope.CommandKey
import dev.hivens.scope.SourceKey
import dev.hivens.services.ScopeLevel

/** The news API: the channels there are with what is loaded of each, and how a module brings one. */
object NewsApi {
    const val ID: String = "nexira.news"

    /**
     * A minor step only adds, a major step removes or changes. Equal to the `nexira.newsApi` Gradle property.
     *
     * 2.0: moved into the package `dev.hivens`.
     *
     * 3.0: a channel is a `NewsSource` a module brings, where there were three by name. [NewsKeys.Channels] is plain data
     * and [NewsKeys.Ask] loads it, where the key handed out feeds with methods. An entry's id is a string and carries its
     * own address, so a surface builds none, and its views, which nothing drew, are gone.
     *
     * 4.0: [NewsItem.text], what an entry says in a line, and [NewsItem.packId], the pack it is about. Its constructor
     * changed.
     */
    val VERSION: ApiVersion = ApiVersion(4, 0)
}

/** The news keys, at app level. */
object NewsKeys {
    const val CHANNELS_ID: String = "news.channels"
    const val ASK_ID: String = "news.ask"

    /** Every channel the modules bring, in the order they bring them, with what is loaded of each. */
    val Channels: SourceKey<List<NewsChannel>> = SourceKey(CHANNELS_ID, ScopeLevel.App)

    /** Loads a channel, or names its address. Nothing is loaded before somebody asks. Does nothing for a channel that is gone. */
    val Ask: CommandKey<NewsRequest> = CommandKey(ASK_ID, ScopeLevel.App)
}

/** A request for [NewsKeys.Ask], of the channel with the id [channel]. */
sealed interface NewsRequest {
    val channel: String

    /** A surface shows the channel: its first page is loaded, unless what is loaded is recent. */
    data class Open(override val channel: String) : NewsRequest

    /** The page after the last one loaded. */
    data class More(override val channel: String) : NewsRequest

    /** The first page again, however recent what is loaded is. */
    data class Reload(override val channel: String) : NewsRequest

    /** Points the channel at [address], for one that has a [NewsChannel.address]. Blank leaves it with none. */
    data class SetAddress(override val channel: String, val address: String) : NewsRequest
}
