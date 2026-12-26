package dev.hivens.auth.smartycraft

import dev.hivens.module.api.ModuleSetting
import dev.hivens.module.api.ModuleStrings
import dev.hivens.module.api.ModuleValues
import dev.hivens.settings.page.api.SettingValue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The two choices the launcher's one settings file kept, taken over by the module and drawn by the settings page. */
class SmartyCraftSettingsTest {

    private fun legacy(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    @Test
    fun `the choices are carried over as the former file holds them, and nothing where it holds neither`() {
        assertNull(SmartyCraftSettingsDomain.imported(legacy("""{"locale":"de"}"""), current = null))
        assertEquals(
            SmartyCraftSettings(agent = false, oneSession = true),
            SmartyCraftSettingsDomain.imported(legacy("""{"useNetworkAgent":false,"experimentalReuseSession":true}"""), current = null),
        )
        val had = SmartyCraftSettings(agent = true, oneSession = true)
        assertEquals(had.copy(agent = false), SmartyCraftSettingsDomain.imported(legacy("""{"useNetworkAgent":false}"""), had), "what the file does not hold is kept")
    }

    @Test
    fun `what is written back is what is read`() {
        for (agent in listOf(true, false)) for (oneSession in listOf(true, false)) {
            val settings = SmartyCraftSettings(agent, oneSession)
            assertEquals(settings, SmartyCraftSettingsDomain.imported(JsonObject(SmartyCraftSettingsDomain.mirrored(settings)), current = null))
        }
    }

    @Test
    fun `each switch of the section reads and changes a choice of its own`() {
        assertNull(ModuleSetting.faultIn(SmartyCraftSection.settings))
        for (setting in SmartyCraftSection.settings) {
            val before = SmartyCraftSettings()
            val stood = ModuleValues(SmartyCraftSection.settings, SmartyCraftSection.valuesOf(before)).toggle(setting.key)
            val after = SmartyCraftSection.changeOf(SettingValue(setting.key, (!stood).toString())).apply(before)
            val values = ModuleValues(SmartyCraftSection.settings, SmartyCraftSection.valuesOf(after))
            assertEquals(!stood, values.toggle(setting.key))
            for (other in SmartyCraftSection.settings - setting) {
                assertEquals(ModuleValues(SmartyCraftSection.settings, SmartyCraftSection.valuesOf(before)).toggle(other.key), values.toggle(other.key))
            }
            assertEquals(before, SmartyCraftSection.changeOf(SettingValue(setting.key, "perhaps")).apply(before))
        }
    }

    @Test
    fun `the section is named in every language the launcher ships`() {
        val keys = SmartyCraftSection.settings.flatMap { listOfNotNull(it.label, it.hint) } + SmartyCraftSection.label
        for (tag in ModuleStrings.SHIPPED_LANGUAGES) assertEquals(emptyList(), keys.filter { SmartyCraftModule.strings.tables[tag]?.get(it).isNullOrBlank() }, tag)
    }
}
