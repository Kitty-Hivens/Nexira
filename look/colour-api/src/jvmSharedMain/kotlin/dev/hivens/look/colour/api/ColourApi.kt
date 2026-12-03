package dev.hivens.look.colour.api

import dev.hivens.widget.model.ApiVersion

/**
 * The colour axis's API: what a module compiles against to ask colour by role ([Ink], [Paint], [Fill],
 * [Line], [Ground], [Media]) and to answer it ([ColourAnswers]) as a provider of the axis [Colour].
 *
 * A module built against it names [ID] and the version it was built against in its manifest, and the
 * loader refuses it where this launcher carries a version that does not serve that one.
 */
object ColourApi {
    /** What a manifest names this API by. */
    const val ID: String = "nexira.look.colour"

    /** The id of the axis [Colour], which a pack, the person's choice and a provider name it by. */
    const val AXIS: String = "colour"

    /**
     * The version of this API and of the axis's contract. A minor step only adds a role. A major step
     * removes or changes one.
     *
     * A module build stamps its manifest from the `nexira.lookColourApi` Gradle property, which a test
     * holds equal to this.
     *
     * 2.0: the axis's module is a module of its own, :look:colour, with the axis's name in its words, and this
     * API is the axis's contract alone.
     */
    val VERSION: ApiVersion = ApiVersion(2, 0)
}
