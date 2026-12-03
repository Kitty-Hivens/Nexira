package dev.hivens.look.colour

import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.colour.api.Colour
import dev.hivens.look.colour.api.ColourApi
import dev.hivens.widget.api.CompiledModule
import dev.hivens.widget.api.ModuleContribution
import dev.hivens.widget.api.ModuleStrings
import dev.hivens.widget.model.ApiVersion

/**
 * The colour axis as the application carries it: compiled in, and read by the look manager whether a
 * document names it or not. It brings the axis [Colour] and nothing else: no keys, no settings, no
 * provider. Which provider answers it is the manager's to pick.
 */
object ColourModule : CompiledModule {
    override val id: String = ColourApi.ID
    override val name: String = Colour.label
    override val strings: ModuleStrings = ModuleStrings.resources(ColourModule::class.java, ColourApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(ColourApi.ID to ColourApi.VERSION)

    // The API's own object lives in the API's package, so the package is read off it.
    override val apiPackages: Map<String, Set<String>> = mapOf(ColourApi.ID to setOf(ColourApi::class.java.name.substringBeforeLast('.')))
    override val requires: Map<String, ApiVersion> = mapOf(LookApi.ID to LookApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(Colour)
}
