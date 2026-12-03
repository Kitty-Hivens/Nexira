package dev.hivens.look.shape.api

import dev.hivens.widget.model.ApiVersion

/**
 * The shape axis's API: what a module compiles against to ask corners and outlines by role ([Shape])
 * and to answer them ([ShapeAnswers]) as a provider of that axis.
 *
 * A module built against it names [ID] and the version it was built against in its manifest, and the
 * loader refuses it where this launcher carries a version that does not serve that one.
 */
object ShapeApi {
    /** What a manifest names this API by. */
    const val ID: String = "nexira.look.shape"

    /** The id of the axis [Shape], which a pack, the person's choice and a provider name it by. */
    const val AXIS: String = "shape"

    /**
     * The version of this API and of the axis's contract. A minor step only adds a role. A major step
     * removes or changes one.
     *
     * A module build stamps its manifest from the `nexira.lookShapeApi` Gradle property, which a test
     * holds equal to this.
     *
     * 2.0: the axis's module is a module of its own, :look:shape, with the axis's name in its words, and this
     * API is the axis's contract alone.
     */
    val VERSION: ApiVersion = ApiVersion(2, 0)
}
