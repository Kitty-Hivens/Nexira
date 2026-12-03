package dev.hivens.notices.api

import dev.hivens.widget.model.ApiVersion

/**
 * The notices API: what another module compiles against to post notices, read what was posted and mute the popups
 * ([NoticesKeys]). The host answers it.
 */
object NoticesApi {
    /** What a manifest names this API by. */
    const val ID: String = "nexira.notices"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a key or a value type. Module
     * builds stamp their manifests from the `nexira.noticesApi` Gradle property, which a test holds equal to this.
     *
     * 2.0: the API moved into the package dev.hivens, beside the domain the project has.
     */
    val VERSION: ApiVersion = ApiVersion(2, 0)
}
