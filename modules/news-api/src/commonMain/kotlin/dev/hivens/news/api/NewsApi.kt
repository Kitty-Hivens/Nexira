package dev.hivens.news.api

import dev.hivens.module.ApiVersion
import dev.hivens.services.ScopeLevel
import dev.hivens.scope.SourceKey

/** The news API: the keys in [NewsKeys]. The host answers it. */
object NewsApi {
    const val ID: String = "nexira.news"

    /**
     * A minor step only adds, a major step removes or changes. Equal to the `nexira.newsApi` Gradle property.
     *
     * 2.0: moved into the package `dev.hivens`.
     */
    val VERSION: ApiVersion = ApiVersion(2, 0)
}

/** The news keys, at app level. */
object NewsKeys {
    const val CHANNELS_ID: String = "news.channels"

    /** The news channels, one feed each. */
    val Channels: SourceKey<NewsChannels> = SourceKey(CHANNELS_ID, ScopeLevel.App)
}
