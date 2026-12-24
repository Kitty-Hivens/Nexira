package dev.hivens.backgrounds.skinema

import dev.hivens.audio.api.AudioApi
import dev.hivens.background.api.BackgroundApi
import dev.hivens.backgrounds.skinema.generated.BackgroundsSkinemaWidgetRegistry
import dev.hivens.i18n.api.I18nApi
import dev.hivens.look.icon.api.IconApi
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.player.api.ChannelPlayer
import dev.hivens.player.api.PlayerApi
import dev.hivens.player.api.PlayerContribution
import dev.hivens.playback.api.PlaybackApi
import dev.hivens.services.LevelServices
import dev.hivens.ui.nx.NxUi
import dev.hivens.widget.api.widgetsOf
import kotlinx.coroutines.CoroutineScope

/** Wallpapers through skinema: what moves, what only its decoder reads, and the sound of either. */
object BackgroundsSkinemaModule : CompiledModule {
    const val ID: String = "nexira.backgrounds.skinema"

    override val id: String = ID
    override val name: String = "backgrounds.skinema.name"
    override val strings: ModuleStrings = ModuleStrings.resources(BackgroundsSkinemaModule::class.java, id)
    override val requires: Map<String, ApiVersion> = mapOf(BackgroundApi.ID to BackgroundApi.VERSION, NxUi.ID to NxUi.VERSION)

    // Without a player there is no channel to link to, and without a provider of the audio API skinema opens a line of its own.
    override val uses: Map<String, ApiVersion> = mapOf(
        PlayerApi.ID to PlayerApi.VERSION,
        PlaybackApi.ID to PlaybackApi.VERSION,
        AudioApi.ID to AudioApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        IconApi.ID to IconApi.VERSION,
    )
    override val contributions: List<ModuleContribution> = listOf(SkinemaWallpapers, Wallpaper, widgetsOf(BackgroundsSkinemaWidgetRegistry))
}

internal object Wallpaper : PlayerContribution {
    override val id: String = "wallpaper"
    override val label: String = "backgrounds.skinema.name"
    override fun open(services: LevelServices, scope: CoroutineScope): ChannelPlayer = WallpaperPlayer(WallpaperClip.linked, scope)
}
