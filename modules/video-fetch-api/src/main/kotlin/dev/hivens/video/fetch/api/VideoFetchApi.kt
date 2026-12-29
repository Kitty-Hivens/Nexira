package dev.hivens.video.fetch.api

import dev.hivens.module.ApiVersion

/**
 * The video fetching API: the address of a video as a file on this machine. [VideoFetchKeys] asks for one and says how far
 * it got, [videoAddress] tells which addresses are videos, and a module that can fetch from another place contributes a
 * [VideoFetcher].
 */
object VideoFetchApi {
    const val ID: String = "nexira.video.fetch"

    /** A minor step only adds, a major step removes or changes. Equal to the `nexira.videoFetchApi` Gradle property. */
    val VERSION: ApiVersion = ApiVersion(1, 0)
}
