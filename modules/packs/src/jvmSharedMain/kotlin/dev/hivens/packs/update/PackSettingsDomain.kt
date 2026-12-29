package dev.hivens.packs.update

import dev.hivens.packs.api.PackUpdateSettings
import dev.hivens.packs.api.RuntimeChangePolicy
import dev.hivens.services.SettingsDomain
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/**
 * What the person chose about packs updating by themselves, in `settings/packs.json`.
 *
 * Before the module kept it, the launcher kept both choices in its one settings file, as `autoUpdatePacks` and
 * `amberUpdatePolicy`. A build from before the move still reads them there, so every choice is written there too, and a
 * choice such a build made there is taken back.
 */
object PackSettingsDomain : SettingsDomain<PackUpdateSettings>("packs", PackUpdateSettings.serializer()) {
    private const val AUTO = "autoUpdatePacks"
    private const val RUNTIME_CHANGE = "amberUpdatePolicy"

    /**
     * The retired master switch of experimental features. Switched off, it switched the pass off as well, whatever [AUTO]
     * stored. Mirrored as on, so an older build that switches it off is seen to have changed something.
     */
    private const val EXPERIMENTAL = "experimentalFeaturesEnabled"

    override fun defaults(): PackUpdateSettings = PackUpdateSettings()

    override fun imported(legacy: JsonObject, current: PackUpdateSettings?): PackUpdateSettings? {
        val experimentalOff = legacy.flag(EXPERIMENTAL) == false
        if (AUTO !in legacy && RUNTIME_CHANGE !in legacy && !experimentalOff) return null
        val base = current ?: defaults()
        val policy = (legacy[RUNTIME_CHANGE] as? JsonPrimitive)?.contentOrNull
        return base.copy(
            auto = if (experimentalOff) false else legacy.flag(AUTO) ?: base.auto,
            runtimeChange = RuntimeChangePolicy.entries.firstOrNull { it.name == policy } ?: base.runtimeChange,
        )
    }

    override fun mirrored(value: PackUpdateSettings): Map<String, JsonElement> = mapOf(
        AUTO to JsonPrimitive(value.auto),
        RUNTIME_CHANGE to JsonPrimitive(value.runtimeChange.name),
        EXPERIMENTAL to JsonPrimitive(true),
    )

    private fun JsonObject.flag(name: String): Boolean? = (this[name] as? JsonPrimitive)?.booleanOrNull
}
