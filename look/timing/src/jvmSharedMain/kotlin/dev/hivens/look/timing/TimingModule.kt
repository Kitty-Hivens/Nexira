package dev.hivens.look.timing

import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.timing.api.Timing
import dev.hivens.look.timing.api.TimingApi
import dev.hivens.widget.api.CompiledModule
import dev.hivens.widget.api.ModuleContribution
import dev.hivens.widget.api.ModuleStrings
import dev.hivens.widget.model.ApiVersion

/**
 * The timing axis as the application carries it: compiled in, and read by the look manager whether a
 * document names it or not. It brings the axis [Timing] and nothing else: no keys, no settings, no
 * provider. Which provider answers it is the manager's to pick.
 */
object TimingModule : CompiledModule {
    override val id: String = TimingApi.ID
    override val name: String = Timing.label
    override val strings: ModuleStrings = ModuleStrings.resources(TimingModule::class.java, TimingApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(TimingApi.ID to TimingApi.VERSION)

    // The API's own object lives in the API's package, so the package is read off it.
    override val apiPackages: Map<String, Set<String>> = mapOf(TimingApi.ID to setOf(TimingApi::class.java.name.substringBeforeLast('.')))
    override val requires: Map<String, ApiVersion> = mapOf(LookApi.ID to LookApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(Timing)
}
