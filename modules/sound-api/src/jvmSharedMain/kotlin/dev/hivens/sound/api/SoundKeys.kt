package dev.hivens.sound.api

import dev.hivens.scope.CommandKey
import dev.hivens.scope.SourceKey
import dev.hivens.services.ScopeLevel
import dev.hivens.services.SettingsChange
import kotlinx.serialization.Serializable

/** What the person set about the interface's sounds. Off until they are asked for. */
@Serializable
data class SoundSettings(
    val enabled: Boolean = false,
    /** From 0 to 1. */
    val volume: Float = 0.6f,
)

/** The sounds' keys, at the app level. */
object SoundKeys {
    const val SETTINGS_ID: String = "sound.settings"
    const val UPDATE_ID: String = "sound.settings.update"
    const val HEARD_ID: String = "sound.heard"

    val Settings: SourceKey<SoundSettings> = SourceKey(SETTINGS_ID, ScopeLevel.App)

    val Update: CommandKey<SettingsChange<SoundSettings>> = CommandKey(UPDATE_ID, ScopeLevel.App)

    /** Whether a sound started now is heard: they are on, not turned down to nothing, and no game runs. */
    val Heard: SourceKey<Boolean> = SourceKey(HEARD_ID, ScopeLevel.App)
}
