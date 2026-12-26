package dev.hivens.auth.smartycraft

import dev.hivens.module.api.ModuleSetting
import dev.hivens.module.api.ModuleValues
import dev.hivens.scope.CommandKey
import dev.hivens.scope.SourceKey
import dev.hivens.services.SettingsChange
import dev.hivens.services.SettingsDomain
import dev.hivens.settings.page.api.SettingValue
import dev.hivens.settings.page.api.SettingsSectionContribution
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/** What the person chose about playing on SmartyCraft's servers. */
@Serializable
internal data class SmartyCraftSettings(
    /** Whether a game that joins is started with the agent. Without it the server refuses the join. */
    val agent: Boolean = true,
    /**
     * Whether a launch and the start of the launcher go with the session there is. A sign-in ends the session before it and
     * asks a two-factor account for a code, and how long a session lasts by itself was never measured, so this is off.
     */
    val oneSession: Boolean = false,
)

/**
 * [SmartyCraftSettings] in `settings/smartycraft.json`.
 *
 * Before the module kept them the launcher did, in its one settings file. A build from before the move still reads them
 * there, so each choice is written there too, and one such a build made is taken back.
 */
internal object SmartyCraftSettingsDomain : SettingsDomain<SmartyCraftSettings>("smartycraft", SmartyCraftSettings.serializer()) {
    private const val AGENT = "useNetworkAgent"
    private const val ONE_SESSION = "experimentalReuseSession"

    override fun defaults(): SmartyCraftSettings = SmartyCraftSettings()

    override fun imported(legacy: JsonObject, current: SmartyCraftSettings?): SmartyCraftSettings? {
        val agent = legacy.flag(AGENT)
        val oneSession = legacy.flag(ONE_SESSION)
        if (agent == null && oneSession == null) return null
        val base = current ?: defaults()
        return SmartyCraftSettings(agent ?: base.agent, oneSession ?: base.oneSession)
    }

    override fun mirrored(value: SmartyCraftSettings): Map<String, JsonElement> =
        mapOf(AGENT to JsonPrimitive(value.agent), ONE_SESSION to JsonPrimitive(value.oneSession))

    private fun JsonObject.flag(name: String): Boolean? = (this[name] as? JsonPrimitive)?.booleanOrNull
}

/** The module's section of the launcher's settings, over [SmartyCraftSettingsDomain]. */
internal object SmartyCraftSection : SettingsSectionContribution {
    private const val AGENT = "agent"
    private const val ONE_SESSION = "oneSession"

    override val id: String = "smartycraft.settings"
    override val label: String = "smartycraft.name"
    override val icon: String = "shield"
    override val settings: List<ModuleSetting> = listOf(
        ModuleSetting.Toggle(AGENT, "smartycraft.agent", default = SmartyCraftSettings().agent, hint = "smartycraft.agent.hint"),
        ModuleSetting.Toggle(ONE_SESSION, "smartycraft.oneSession", default = SmartyCraftSettings().oneSession, hint = "smartycraft.oneSession.hint"),
    )
    override val values: SourceKey<Map<String, String>> = SourceKey("smartycraft.settings.values")
    override val change: CommandKey<SettingValue> = CommandKey("smartycraft.settings.set")

    fun valuesOf(settings: SmartyCraftSettings): Map<String, String> =
        mapOf(AGENT to ModuleValues.encode(settings.agent), ONE_SESSION to ModuleValues.encode(settings.oneSession))

    /** [set] as a change of the settings, or none for a value that is no switch's and a key that is not here. */
    fun changeOf(set: SettingValue): SettingsChange<SmartyCraftSettings> = SettingsChange { now ->
        val on = set.value.toBooleanStrictOrNull()
        when {
            on == null -> now
            set.key == AGENT -> now.copy(agent = on)
            set.key == ONE_SESSION -> now.copy(oneSession = on)
            else -> now
        }
    }
}
