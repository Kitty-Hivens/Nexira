package dev.hivens.video.skinema

import dev.hivens.audio.api.AudioApi
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.playback.api.PlaybackApi
import dev.hivens.video.api.VideoApi

/** Skinema as the engine of the video API. The API finds [SkinemaVideos] itself, so there is nothing to contribute. */
object VideoSkinemaModule : CompiledModule {
    override val id: String = "nexira.video.skinema"
    override val name: String = "video.skinema.name"
    override val strings: ModuleStrings = ModuleStrings.resources(VideoSkinemaModule::class.java, id)
    override val provides: Map<String, ApiVersion> = mapOf(VideoApi.ID to VideoApi.VERSION)

    // Without a provider of the audio API skinema opens a line of its own. A video is a playback, and no engine of those is
    // asked for one.
    override val uses: Map<String, ApiVersion> = mapOf(AudioApi.ID to AudioApi.VERSION, PlaybackApi.ID to PlaybackApi.VERSION)
    override val contributions: List<ModuleContribution> = emptyList()
}
