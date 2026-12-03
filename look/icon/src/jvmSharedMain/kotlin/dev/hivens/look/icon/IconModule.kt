package dev.hivens.look.icon

import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.icon.api.Icon
import dev.hivens.look.icon.api.IconApi
import dev.hivens.widget.api.CompiledModule
import dev.hivens.widget.api.ModuleContribution
import dev.hivens.widget.api.ModuleStrings
import dev.hivens.widget.model.ApiVersion

/**
 * The icon axis as the application carries it: compiled in, and read by the look manager whether a
 * document names it or not. It brings the axis [Icon] and nothing else: no keys, no settings, no
 * provider. Which provider answers it is the manager's to pick.
 */
object IconModule : CompiledModule {
    override val id: String = IconApi.ID
    override val name: String = Icon.label
    override val strings: ModuleStrings = ModuleStrings.resources(IconModule::class.java, IconApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(IconApi.ID to IconApi.VERSION)

    // The API's own object lives in the API's package, so the package is read off it.
    override val apiPackages: Map<String, Set<String>> = mapOf(IconApi.ID to setOf(IconApi::class.java.name.substringBeforeLast('.')))
    override val requires: Map<String, ApiVersion> = mapOf(LookApi.ID to LookApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(Icon)
}
