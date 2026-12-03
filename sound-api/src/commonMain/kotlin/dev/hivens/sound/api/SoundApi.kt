package dev.hivens.sound.api

import dev.hivens.widget.model.ApiVersion

/**
 * The sound API: what another module compiles against to make a sound, a [SoundClip] played through the
 * [SoundOut] the composition holds. The host answers it.
 */
object SoundApi {
    /** What a manifest names this API by. */
    const val ID: String = "nexira.sound"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a member. Module builds
     * stamp their manifests from the `nexira.soundApi` Gradle property, which a test holds equal to this.
     *
     * 2.0: the API moved into the package dev.hivens, beside the domain the project has.
     */
    val VERSION: ApiVersion = ApiVersion(2, 0)
}
