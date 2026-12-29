package dev.hivens.notices.api

import dev.hivens.module.ApiVersion

/**
 * The notices API: what another module compiles against to post notices and read what was posted ([NoticesKeys]).
 * Answered by the notices module. Whether popups show at once is the business of whatever draws them.
 */
object NoticesApi {
    /** What a manifest names this API by. */
    const val ID: String = "nexira.notices"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a key or a value type. Module
     * builds stamp their manifests from the `nexira.noticesApi` Gradle property, which a test holds equal to this.
     *
     * 2.0: the API moved into the package dev.hivens, beside the domain the project has.
     *
     * 3.0: a button is data, a label and a [NoticeCall], which may name another for where nothing answers it. Muting the popups is out of the API: it belongs to what draws
     * them.
     */
    val VERSION: ApiVersion = ApiVersion(3, 0)
}
