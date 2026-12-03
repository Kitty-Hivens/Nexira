package dev.hivens.look.shape

import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.shape.api.Shape
import dev.hivens.look.shape.api.ShapeApi
import dev.hivens.widget.api.CompiledModule
import dev.hivens.widget.api.ModuleContribution
import dev.hivens.widget.api.ModuleStrings
import dev.hivens.widget.model.ApiVersion

/**
 * The shape axis as the application carries it: compiled in, and read by the look manager whether a
 * document names it or not. It brings the axis [Shape] and nothing else: no keys, no settings, no
 * provider. Which provider answers it is the manager's to pick.
 */
object ShapeModule : CompiledModule {
    override val id: String = ShapeApi.ID
    override val name: String = Shape.label
    override val strings: ModuleStrings = ModuleStrings.resources(ShapeModule::class.java, ShapeApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(ShapeApi.ID to ShapeApi.VERSION)

    // The API's own object lives in the API's package, so the package is read off it.
    override val apiPackages: Map<String, Set<String>> = mapOf(ShapeApi.ID to setOf(ShapeApi::class.java.name.substringBeforeLast('.')))
    override val requires: Map<String, ApiVersion> = mapOf(LookApi.ID to LookApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(Shape)
}
