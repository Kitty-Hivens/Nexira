package dev.hivens.update.module

import dev.hivens.services.SettingsDomain
import dev.hivens.update.api.LauncherUpdateMode
import dev.hivens.update.api.LauncherUpdateSettings
import dev.hivens.update.api.ReleaseChannel
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/**
 * What the person chose about the launcher's own update, in `update.json`.
 *
 * Before the module kept it, the launcher kept the four choices in its one settings file, as `launcherUpdates`,
 * `updateChannel`, `nightlyChannel` and `mandatoryUpdatesEnabled`. A build from before the move still reads them there,
 * so every choice is written there too, and a choice such a build made there is taken back.
 */
object UpdateSettingsDomain : SettingsDomain<LauncherUpdateSettings>("update", LauncherUpdateSettings.serializer()) {
    private const val MODE = "launcherUpdates"
    private const val CHANNEL = "updateChannel"
    private const val NIGHTLIES = "nightlyChannel"
    private const val MANDATORY = "mandatoryUpdatesEnabled"

    /**
     * The retired master switch of experimental features. Switched off, it switched off the published floor as well,
     * whatever that choice stored, so a file that still has it off is read as the floor not being kept.
     */
    private const val EXPERIMENTAL = "experimentalFeaturesEnabled"

    override fun defaults(): LauncherUpdateSettings = LauncherUpdateSettings()

    override fun imported(legacy: JsonObject, current: LauncherUpdateSettings?): LauncherUpdateSettings? {
        if (listOf(MODE, CHANNEL, NIGHTLIES, MANDATORY).none { it in legacy }) return null
        val base = current ?: defaults()
        val experimentalOff = legacy.flag(EXPERIMENTAL) == false
        return base.copy(
            mode = legacy.text(MODE)?.let { name -> LauncherUpdateMode.entries.firstOrNull { it.name == name } } ?: base.mode,
            channel = legacy.text(CHANNEL)?.let { name -> ReleaseChannel.entries.firstOrNull { it.name == name } } ?: base.channel,
            nightlies = legacy.flag(NIGHTLIES) ?: base.nightlies,
            mandatory = if (experimentalOff) false else legacy.flag(MANDATORY) ?: base.mandatory,
        )
    }

    override fun mirrored(value: LauncherUpdateSettings): Map<String, JsonElement> = mapOf(
        MODE to JsonPrimitive(value.mode.name),
        CHANNEL to JsonPrimitive(value.channel.name),
        NIGHTLIES to JsonPrimitive(value.nightlies),
        MANDATORY to JsonPrimitive(value.mandatory),
    )

    private fun JsonObject.text(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.flag(name: String): Boolean? = (this[name] as? JsonPrimitive)?.booleanOrNull
}
