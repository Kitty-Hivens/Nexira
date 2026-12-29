package dev.hivens.playback.api

import dev.hivens.module.ApiVersion

/**
 * The playback API: playing one source at a time. [PlaybackEngine] opens a [Playback], and its [PlaybackState] says what
 * it is doing and where it is.
 *
 * It knows no queue, no repeat and no controls: those are the player's, in `player-api`, which is built on this. Where the
 * sound leaves is `audio-api`'s, which the engine asks.
 */
object PlaybackApi {
    const val ID: String = "nexira.playback"

    /** A minor step only adds, a major step removes or changes. Equal to the `nexira.playbackApi` Gradle property. */
    val VERSION: ApiVersion = ApiVersion(1, 0)
}
