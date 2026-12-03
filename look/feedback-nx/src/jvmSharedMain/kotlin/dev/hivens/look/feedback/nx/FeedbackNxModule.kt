package dev.hivens.look.feedback.nx

import dev.hivens.look.manager.api.LookAnswers
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.manager.api.LookContext
import dev.hivens.look.manager.api.LookProvider
import dev.hivens.look.colour.api.ColourApi
import dev.hivens.look.feedback.api.Feedback
import dev.hivens.look.feedback.api.FeedbackAnswers
import dev.hivens.look.feedback.api.FeedbackApi
import dev.hivens.widget.api.CompiledModule
import dev.hivens.widget.api.ModuleContribution
import dev.hivens.widget.api.ModuleStrings
import dev.hivens.widget.model.ApiVersion

/**
 * The nx feedback provider as the application carries it: compiled in, and brought in by the look
 * manager where the person's choice names nx for feedback. It answers the feedback axis
 * ([NxFeedbackProvider]) and keeps nothing of the person's: nx's feedback has no setting.
 */
object FeedbackNxModule : CompiledModule {
    /** What a document names this module by. */
    const val ID: String = "nexira.look.feedback.nx"

    /** The family it answers the feedback axis as, which a pack names it by. */
    const val FAMILY: String = "nx"

    override val id: String = ID
    override val name: String = "feedback.nx.name"
    override val strings: ModuleStrings = ModuleStrings.resources(FeedbackNxModule::class.java, ID)
    override val requires: Map<String, ApiVersion> = mapOf(LookApi.ID to LookApi.VERSION, FeedbackApi.ID to FeedbackApi.VERSION)

    // A press with no colour of its own leaves the ink of the plane it is drawn on, or the colour axis's main ink.
    override val uses: Map<String, ApiVersion> = mapOf(ColourApi.ID to ColourApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(NxFeedbackProvider)
}

/**
 * The nx family of the feedback axis: nx's state layers ([nxFeedbackAnswers]). They
 * depend on nothing the person chose, so the window drawn before the host is up gets the same
 * answers as the shell, and they never change while open.
 */
internal object NxFeedbackProvider : LookProvider<FeedbackAnswers> {
    override val axis: String = Feedback.id
    override val family: String = FeedbackNxModule.FAMILY
    override val contract = FeedbackApi.VERSION
    override val label: String = "feedback.nx.provider"

    override fun open(context: LookContext): LookAnswers<FeedbackAnswers> = LookAnswers.of(nxFeedbackAnswers())
}
