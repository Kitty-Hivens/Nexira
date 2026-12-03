package dev.hivens.look.stroke.api

import dev.hivens.widget.model.ApiVersion

/**
 * The stroke axis's API: what a module compiles against to ask strokes by role ([Stroke]) and to answer
 * them ([StrokeAnswers]) as a provider of that axis.
 *
 * A module built against it names [ID] and the version it was built against in its manifest, and the
 * loader refuses it where this launcher carries a version that does not serve that one.
 */
object StrokeApi {
    /** What a manifest names this API by. */
    const val ID: String = "nexira.look.stroke"

    /** The id of the axis [Stroke], which a pack, the person's choice and a provider name it by. */
    const val AXIS: String = "stroke"

    /**
     * The version of this API and of the axis's contract. A minor step only adds a role. A major step
     * removes or changes one, or changes what a role is asked with.
     *
     * A module build stamps its manifest from the `nexira.lookStrokeApi` Gradle property, which a test
     * holds equal to this.
     *
     * 2.0: the axis's module is a module of its own, :look:stroke, with the axis's name in its words, and this
     * API is the axis's contract alone.
     */
    val VERSION: ApiVersion = ApiVersion(2, 0)
}
