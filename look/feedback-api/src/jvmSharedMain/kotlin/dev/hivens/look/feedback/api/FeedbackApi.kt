package dev.hivens.look.feedback.api

import dev.hivens.widget.model.ApiVersion

/**
 * The feedback axis's API: what a module compiles against to ask how a widget answers an interaction
 * ([Feedback]) and to answer it ([FeedbackAnswers]) as a provider of that axis.
 *
 * A module built against it names [ID] and the version it was built against in its manifest, and the
 * loader refuses it where this launcher carries a version that does not serve that one.
 */
object FeedbackApi {
    /** What a manifest names this API by. */
    const val ID: String = "nexira.look.feedback"

    /** The id of the axis [Feedback], which a pack, the person's choice and a provider name it by. */
    const val AXIS: String = "feedback"

    /**
     * The version of this API and of the axis's contract. A minor step only adds a role or a target. A
     * major step removes or changes one.
     *
     * A module build stamps its manifest from the `nexira.lookFeedbackApi` Gradle property, which a test
     * holds equal to this.
     *
     * 2.0: the axis's module is a module of its own, :look:feedback, with the axis's name in its words, and this
     * API is the axis's contract alone.
     */
    val VERSION: ApiVersion = ApiVersion(2, 0)
}
