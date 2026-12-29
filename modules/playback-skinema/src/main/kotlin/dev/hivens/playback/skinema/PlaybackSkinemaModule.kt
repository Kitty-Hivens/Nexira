package dev.hivens.playback.skinema

import dev.hivens.audio.api.AudioApi
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.playback.api.PlaybackApi

/** Skinema as the engine of the playback API. The API finds [SkinemaEngine] itself, so there is nothing to contribute. */
object PlaybackSkinemaModule : CompiledModule {
    override val id: String = "nexira.playback.skinema"
    override val name: String = "playback.skinema.name"
    override val strings: ModuleStrings = ModuleStrings.resources(PlaybackSkinemaModule::class.java, id)
    override val provides: Map<String, ApiVersion> = mapOf(PlaybackApi.ID to PlaybackApi.VERSION)

    // Without a provider of the audio API skinema opens a line of its own.
    override val uses: Map<String, ApiVersion> = mapOf(AudioApi.ID to AudioApi.VERSION)
    override val contributions: List<ModuleContribution> = emptyList()
}
