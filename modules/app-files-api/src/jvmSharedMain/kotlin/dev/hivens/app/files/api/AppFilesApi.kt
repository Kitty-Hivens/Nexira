package dev.hivens.app.files.api

import dev.hivens.module.ApiVersion

/** The API a module names to read where the application keeps its files. See [AppFiles]. */
object AppFilesApi {
    /** What a manifest names this API by. */
    const val ID: String = "nexira.app.files"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a member. The module builds
     * stamp their manifests from the `nexira.appFilesApi` Gradle property, which a test holds equal to this.
     */
    val VERSION: ApiVersion = ApiVersion(1, 0)
}
