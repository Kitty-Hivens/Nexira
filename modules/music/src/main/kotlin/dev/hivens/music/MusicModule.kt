package dev.hivens.music

import dev.hivens.i18n.api.I18nApi
import dev.hivens.i18n.api.Translations
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.playback.api.PlaybackApi
import dev.hivens.playback.api.PlaybackEngine
import dev.hivens.player.api.ChannelPlayer
import dev.hivens.player.api.PlayerApi
import dev.hivens.player.api.PlayerContribution
import dev.hivens.scope.CommandKey
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.SourceKey
import dev.hivens.services.LevelServices
import dev.hivens.services.SettingsChange
import dev.hivens.services.SettingsStores
import dev.hivens.services.find
import dev.hivens.video.api.VideoApi
import kotlinx.coroutines.CoroutineScope

/** The music, as a player of the channel. */
object MusicModule : CompiledModule {
    const val ID: String = "nexira.music"

    override val id: String = ID
    override val name: String = "music.name"
    override val strings: ModuleStrings = ModuleStrings.resources(MusicModule::class.java, ID)
    override val requires: Map<String, ApiVersion> = mapOf(PlayerApi.ID to PlayerApi.VERSION)

    // Without an engine the queue is there and nothing in it plays. Without the last a video with no cover shows a note.
    override val uses: Map<String, ApiVersion> = mapOf(
        PlaybackApi.ID to PlaybackApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        VideoApi.ID to VideoApi.VERSION,
    )
    override val contributions: List<ModuleContribution> = listOf(MusicKeys, Music)
}

/** The module's own settings, in no API. */
internal object MusicKeys : KeyContribution {
    private val Settings: SourceKey<MusicSettings> = SourceKey("music.settings")
    private val Update: CommandKey<SettingsChange<MusicSettings>> = CommandKey("music.settings.update")

    override val id: String = "music.keys"
    override val label: String = "Music"

    override fun declare(keys: ModuleKeys) = keys.settings(MusicSettingsDomain, Settings, Update)
}

internal object Music : PlayerContribution {
    override val id: String = "music"
    override val label: String = "music.name"

    override fun open(services: LevelServices, scope: CoroutineScope): ChannelPlayer = MusicPlayer(
        engine = PlaybackEngine.found,
        settings = services.find<SettingsStores>()?.of(MusicSettingsDomain),
        streamName = { services.find<Translations>()?.strings(MusicModule.ID)?.text("music.stream") },
        scope = scope,
    )
}
