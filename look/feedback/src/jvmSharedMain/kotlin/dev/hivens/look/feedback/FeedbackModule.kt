package dev.hivens.look.feedback

import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.feedback.api.Feedback
import dev.hivens.look.feedback.api.FeedbackApi
import dev.hivens.widget.api.CompiledModule
import dev.hivens.widget.api.ModuleContribution
import dev.hivens.widget.api.ModuleStrings
import dev.hivens.widget.model.ApiVersion

/**
 * The feedback axis as the application carries it: compiled in, and read by the look manager whether a
 * document names it or not. It brings the axis [Feedback] and nothing else: no keys, no settings, no
 * provider. Which provider answers it is the manager's to pick.
 */
object FeedbackModule : CompiledModule {
    override val id: String = FeedbackApi.ID
    override val name: String = Feedback.label
    override val strings: ModuleStrings = ModuleStrings.resources(FeedbackModule::class.java, FeedbackApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(FeedbackApi.ID to FeedbackApi.VERSION)

    // The API's own object lives in the API's package, so the package is read off it.
    override val apiPackages: Map<String, Set<String>> = mapOf(FeedbackApi.ID to setOf(FeedbackApi::class.java.name.substringBeforeLast('.')))
    override val requires: Map<String, ApiVersion> = mapOf(LookApi.ID to LookApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(Feedback)
}
