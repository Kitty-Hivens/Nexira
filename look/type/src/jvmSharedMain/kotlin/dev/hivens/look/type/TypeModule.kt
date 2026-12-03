package dev.hivens.look.type

import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.type.api.Type
import dev.hivens.look.type.api.TypeApi
import dev.hivens.widget.api.CompiledModule
import dev.hivens.widget.api.ModuleContribution
import dev.hivens.widget.api.ModuleStrings
import dev.hivens.widget.model.ApiVersion

/**
 * The type axis as the application carries it: compiled in, and read by the look manager whether a
 * document names it or not. It brings the axis [Type] and nothing else: no keys, no settings, no
 * provider. Which provider answers it is the manager's to pick.
 */
object TypeModule : CompiledModule {
    override val id: String = TypeApi.ID
    override val name: String = Type.label
    override val strings: ModuleStrings = ModuleStrings.resources(TypeModule::class.java, TypeApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(TypeApi.ID to TypeApi.VERSION)

    // The API's own object lives in the API's package, so the package is read off it.
    override val apiPackages: Map<String, Set<String>> = mapOf(TypeApi.ID to setOf(TypeApi::class.java.name.substringBeforeLast('.')))
    override val requires: Map<String, ApiVersion> = mapOf(LookApi.ID to LookApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(Type)
}
