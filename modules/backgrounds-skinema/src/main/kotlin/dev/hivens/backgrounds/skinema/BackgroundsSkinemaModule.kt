package dev.hivens.backgrounds.skinema

import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.player.api.ChannelPlayer
import dev.hivens.player.api.PlayerApi
import dev.hivens.player.api.PlayerContribution
import dev.hivens.playback.api.PlaybackApi
import dev.hivens.services.LevelServices
import kotlinx.coroutines.CoroutineScope

/** Video wallpapers through skinema. */
object BackgroundsSkinemaModule : CompiledModule {
    override val id: String = "nexira.backgrounds.skinema"
    override val name: String = "backgrounds.skinema.name"
    override val strings: ModuleStrings = ModuleStrings.resources(BackgroundsSkinemaModule::class.java, id)
    override val requires: Map<String, ApiVersion> = mapOf(PlayerApi.ID to PlayerApi.VERSION, PlaybackApi.ID to PlaybackApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(Wallpaper)
}

internal object Wallpaper : PlayerContribution {
    override val id: String = "wallpaper"
    override val label: String = "backgrounds.skinema.name"
    override fun open(services: LevelServices, scope: CoroutineScope): ChannelPlayer = WallpaperPlayer(WallpaperClip.linked, scope)
}
