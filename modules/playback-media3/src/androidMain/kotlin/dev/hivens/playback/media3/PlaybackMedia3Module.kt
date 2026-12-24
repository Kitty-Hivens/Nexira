package dev.hivens.playback.media3

import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.playback.api.PlaybackApi

/** Media3 as the engine of the playback API. The API finds [Media3Engine] itself, so there is nothing to contribute. */
object PlaybackMedia3Module : CompiledModule {
    override val id: String = "nexira.playback.media3"
    override val name: String = "playback.media3.name"
    override val strings: ModuleStrings = ModuleStrings.resources(PlaybackMedia3Module::class.java, id)
    override val provides: Map<String, ApiVersion> = mapOf(PlaybackApi.ID to PlaybackApi.VERSION)
    override val contributions: List<ModuleContribution> = emptyList()
}
