package dev.hivens.video.api

import dev.hivens.module.ApiVersion

/**
 * The video API: a playback with a picture. [VideoEngine] opens a [Video], which is played as anything else through
 * `playback-api` and drawn where it is asked to be.
 *
 * It knows no controls and no addresses: the first are the player's that is built on it, the second are `video-fetch-api`'s.
 */
object VideoApi {
    const val ID: String = "nexira.video"

    /** A minor step only adds, a major step removes or changes. Equal to the `nexira.videoApi` Gradle property. */
    val VERSION: ApiVersion = ApiVersion(1, 0)
}
