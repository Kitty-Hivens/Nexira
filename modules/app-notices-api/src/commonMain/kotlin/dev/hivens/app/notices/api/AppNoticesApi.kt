package dev.hivens.app.notices.api

import dev.hivens.module.ApiVersion

/** The API of third-party notices: what the running assembly ships from others, and the licenses. See [AppNotices]. */
public object AppNoticesApi {
    public const val ID: String = "nexira.app.notices"

    /** A minor step only adds, a major step removes or changes. Equal to the `nexira.appNoticesApi` Gradle property. */
    public val VERSION: ApiVersion = ApiVersion(1, 0)
}
