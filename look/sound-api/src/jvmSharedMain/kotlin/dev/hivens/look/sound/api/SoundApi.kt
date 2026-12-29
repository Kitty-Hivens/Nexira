package dev.hivens.look.sound.api

import dev.hivens.module.ApiVersion

/**
 * The sound axis's API: what a module compiles against to ask the sound of what happens under the person's hand
 * ([Sound], [rememberSounds]) and to answer it ([SoundAnswers]) as a provider of that axis.
 *
 * A module built against it names [ID] and the version it was built against in its manifest, and the loader refuses
 * it where this launcher carries a version that does not serve that one.
 */
object SoundApi {
    /** What a manifest names this API by. */
    const val ID: String = "nexira.look.sound"

    /** The id of the axis [Sound], which a pack, the person's choice and a provider name it by. */
    const val AXIS: String = "sound"

    /**
     * The version of this API and of the axis's contract. A minor step only adds a role. A major step removes or
     * changes one.
     *
     * A module build stamps its manifest from the `nexira.lookSoundApi` Gradle property, which a test holds equal to
     * this.
     *
     * 1.1: [SoundRole.Step], a value moved one step of many.
     *
     * 2.0: the axis's module is a module of its own, :look:sound, with the axis's name in its words, and this
     * API is the axis's contract alone.
     *
     * 2.1: [Sounds] and [rememberSounds], any role at any pitch, worked out as it is played.
     */
    val VERSION: ApiVersion = ApiVersion(2, 1)
}
