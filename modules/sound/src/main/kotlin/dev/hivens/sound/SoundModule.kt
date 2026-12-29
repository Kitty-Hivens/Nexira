package dev.hivens.sound

import dev.hivens.audio.api.AudioApi
import dev.hivens.i18n.api.I18nApi
import dev.hivens.i18n.api.I18nKeys
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.player.api.PlayerApi
import dev.hivens.player.api.PlayerKeys
import dev.hivens.player.api.PlayerStatus
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.flowSource
import dev.hivens.services.SettingsDomain
import dev.hivens.sessions.api.SessionKeys
import dev.hivens.sessions.api.SessionsApi
import dev.hivens.sound.api.SoundApi
import dev.hivens.sound.api.SoundKeys
import dev.hivens.sound.api.SoundSettings
import kotlinx.coroutines.flow.MutableStateFlow

/** The interface's sounds: the mixer they are played through, and what the person set about them. */
object SoundModule : CompiledModule {
    override val id: String = SoundApi.ID
    override val name: String = "sound.module.name"
    override val strings: ModuleStrings = ModuleStrings.resources(SoundModule::class.java, id)
    override val provides: Map<String, ApiVersion> = mapOf(SoundApi.ID to SoundApi.VERSION)

    // The stream, the games that silence it, the music it is quiet under and the words it is named in. Each is done without.
    override val uses: Map<String, ApiVersion> = mapOf(
        AudioApi.ID to AudioApi.VERSION,
        SessionsApi.ID to SessionsApi.VERSION,
        PlayerApi.ID to PlayerApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
    )
    override val contributions: List<ModuleContribution> = listOf(SoundModuleKeys)
}

/** `settings/sound.json`. */
internal object SoundSettingsDomain : SettingsDomain<SoundSettings>("sound", SoundSettings.serializer()) {
    override fun defaults(): SoundSettings = SoundSettings()
}

internal object SoundModuleKeys : KeyContribution {
    override val id: String = "sound.keys"
    override val label: String = "Sound"

    override fun declare(keys: ModuleKeys) {
        keys.settings(SoundSettingsDomain, SoundKeys.Settings, SoundKeys.Update)
        // Made when the first sound is about to be played, which is when the mixer has to know.
        keys.source(SoundKeys.Heard, sample = { false }) { app ->
            app.find(I18nKeys.Words)?.state?.let { words -> LauncherSounds.name = { words.value.strings(SoundModule.id).text(SoundModule.name) } }
            val settings = app.find(SoundKeys.Settings)?.state ?: MutableStateFlow(SoundSettings())
            val games = app.find(SessionKeys.Active)?.state ?: MutableStateFlow(emptyMap())
            val music = app.find(PlayerKeys.Now)?.state
            flowSource(heard(LauncherSounds.mixer, settings, games.mapped(app.coroutineScope) { it.isNotEmpty() }, music?.mapped(app.coroutineScope) { it.status == PlayerStatus.Playing }, app.coroutineScope))
        }
    }
}
