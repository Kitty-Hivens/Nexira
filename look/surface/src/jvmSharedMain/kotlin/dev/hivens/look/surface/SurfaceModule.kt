package dev.hivens.look.surface

import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.surface.api.Surface
import dev.hivens.look.surface.api.SurfaceApi
import dev.hivens.widget.api.CompiledModule
import dev.hivens.widget.api.ModuleContribution
import dev.hivens.widget.api.ModuleStrings
import dev.hivens.widget.model.ApiVersion

/**
 * The surface axis as the application carries it: compiled in, and read by the look manager whether a
 * document names it or not. It brings the axis [Surface] and nothing else: no keys, no settings, no
 * provider. Which provider answers it is the manager's to pick.
 */
object SurfaceModule : CompiledModule {
    override val id: String = SurfaceApi.ID
    override val name: String = Surface.label
    override val strings: ModuleStrings = ModuleStrings.resources(SurfaceModule::class.java, SurfaceApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(SurfaceApi.ID to SurfaceApi.VERSION)

    // The API's own object lives in the API's package, so the package is read off it.
    override val apiPackages: Map<String, Set<String>> = mapOf(SurfaceApi.ID to setOf(SurfaceApi::class.java.name.substringBeforeLast('.')))
    override val requires: Map<String, ApiVersion> = mapOf(LookApi.ID to LookApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(Surface)
}
