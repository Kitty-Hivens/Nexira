package hivens.news.api

import hivens.widget.model.ApiVersion
import hivens.widget.model.ScopeLevel
import hivens.widget.model.SourceKey

/**
 * The news API: what another module compiles against to read the news the launcher can show ([NewsKeys]). The host
 * answers it.
 */
object NewsApi {
    /** What a manifest names this API by. */
    const val ID: String = "nexira.news"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a key or a value type. Module
     * builds stamp their manifests from the `nexira.newsApi` Gradle property, which a test holds equal to this.
     */
    val VERSION: ApiVersion = ApiVersion(1, 0)
}

/** The news' keys, at the app level. */
object NewsKeys {
    const val CHANNELS_ID: String = "news.channels"

    /** The news channels the launcher can show, each its own feed. */
    val Channels: SourceKey<NewsChannels> = SourceKey(CHANNELS_ID, ScopeLevel.App)
}
