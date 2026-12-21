package dev.hivens.audio.api

import dev.hivens.module.ApiVersion

/**
 * The audio API: an output stream for a decoder's samples, one stream per track. `audio-libsound` answers it. Without
 * a provider each decoder opens its own line.
 *
 * Not the mixer: short clips held in memory go through [dev.hivens.sound.api.SoundOut]. A decoder gets a stream of its
 * own because the rate the device drains it is the player's clock.
 */
public object AudioApi {
    public const val ID: String = "nexira.audio"

    /**
     * A minor step only adds, a major step removes or changes. Equal to the `nexira.audioApi` Gradle property, which a
     * test holds.
     *
     * 1.0: the output, its latency and its role.
     */
    public val VERSION: ApiVersion = ApiVersion(1, 0)
}
