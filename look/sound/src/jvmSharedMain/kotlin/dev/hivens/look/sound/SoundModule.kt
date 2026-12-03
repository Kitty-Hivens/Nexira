package dev.hivens.look.sound

import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.sound.api.Sound
import dev.hivens.look.sound.api.SoundApi
import dev.hivens.widget.api.CompiledModule
import dev.hivens.widget.api.ModuleContribution
import dev.hivens.widget.api.ModuleStrings
import dev.hivens.widget.model.ApiVersion

/**
 * The sound axis as the application carries it: compiled in, and read by the look manager whether a document names
 * it or not. It brings the axis [Sound] and nothing else: no keys, no settings, no provider. Which provider answers it
 * is the manager's to pick.
 */
object SoundModule : CompiledModule {
    override val id: String = SoundApi.ID
    override val name: String = Sound.label
    override val strings: ModuleStrings = ModuleStrings.resources(SoundModule::class.java, SoundApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(SoundApi.ID to SoundApi.VERSION)

    // The API's own object lives in the API's package, so the package is read off it.
    override val apiPackages: Map<String, Set<String>> = mapOf(SoundApi.ID to setOf(SoundApi::class.java.name.substringBeforeLast('.')))
    override val requires: Map<String, ApiVersion> = mapOf(LookApi.ID to LookApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(Sound)
}
