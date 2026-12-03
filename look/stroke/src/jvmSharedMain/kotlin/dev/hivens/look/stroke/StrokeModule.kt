package dev.hivens.look.stroke

import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.stroke.api.Stroke
import dev.hivens.look.stroke.api.StrokeApi
import dev.hivens.widget.api.CompiledModule
import dev.hivens.widget.api.ModuleContribution
import dev.hivens.widget.api.ModuleStrings
import dev.hivens.widget.model.ApiVersion

/**
 * The stroke axis as the application carries it: compiled in, and read by the look manager whether a
 * document names it or not. It brings the axis [Stroke] and nothing else: no keys, no settings, no
 * provider. Which provider answers it is the manager's to pick.
 */
object StrokeModule : CompiledModule {
    override val id: String = StrokeApi.ID
    override val name: String = Stroke.label
    override val strings: ModuleStrings = ModuleStrings.resources(StrokeModule::class.java, StrokeApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(StrokeApi.ID to StrokeApi.VERSION)

    // The API's own object lives in the API's package, so the package is read off it.
    override val apiPackages: Map<String, Set<String>> = mapOf(StrokeApi.ID to setOf(StrokeApi::class.java.name.substringBeforeLast('.')))
    override val requires: Map<String, ApiVersion> = mapOf(LookApi.ID to LookApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(Stroke)
}
