package dev.hivens.app.notices.api

import dev.hivens.module.ApiVersion

/**
 * The application notices API: what this application ships from others and the licenses it is under, for every part
 * that shows them.
 *
 * The contract alone. What an assembly ships is its build's to say, and the module that answers this reads that.
 */
public object AppNoticesApi {
    /** What a manifest names this API by. */
    public const val ID: String = "nexira.app.notices"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a member.
     * Module builds stamp their manifests from the `nexira.appNoticesApi` Gradle property, which
     * a test holds equal to this.
     */
    public val VERSION: ApiVersion = ApiVersion(1, 0)
}
