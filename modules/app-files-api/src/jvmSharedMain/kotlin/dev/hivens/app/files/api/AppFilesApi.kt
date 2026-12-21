package dev.hivens.app.files.api

import dev.hivens.module.ApiVersion

/** The API of the application's data folder. See [AppFiles]. */
object AppFilesApi {
    const val ID: String = "nexira.app.files"

    /** A minor step only adds, a major step removes or changes. Equal to the `nexira.appFilesApi` Gradle property. */
    val VERSION: ApiVersion = ApiVersion(1, 0)
}
