package dev.hivens.audio.api

import dev.hivens.module.ApiVersion

/**
 * The audio API: where a module's decoded sound leaves the launcher.
 *
 * It is the contract alone. Which backend answers it is the assembly's choice, the way a window
 * contract is answered by one window provider: `audio-libsound` speaks to the sound server the
 * machine runs, and a build that names no provider has nobody answering, which is an ordinary
 * answer and not a failure.
 *
 * It is NOT the mixer. [dev.hivens.sound.api.SoundOut] is how a module plays a clip it holds in
 * memory, and many of those are mixed into one stream. This is the other kind: a decoder pushing
 * samples as it makes them, on a stream of its own, because the rate the device drains that stream
 * is the clock its player runs on. A decoder mixed in with the clips would have its timing taken
 * away from it, and the picture would drift from the sound.
 */
public object AudioApi {
    /** What a manifest names this API by. */
    public const val ID: String = "nexira.audio"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a member.
     * Module builds stamp their manifests from the `nexira.audioApi` Gradle property, which a test
     * holds equal to this.
     *
     * 1.0: the output, the depth it is asked at, and the key it is read through.
     */
    public val VERSION: ApiVersion = ApiVersion(1, 0)
}
