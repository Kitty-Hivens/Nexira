package dev.hivens.update.module

import dev.hivens.update.api.LauncherUpdateMode
import dev.hivens.update.api.LauncherUpdateSettings
import dev.hivens.update.api.ReleaseChannel
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The four choices the launcher's one settings file kept, taken over by the update's own domain and written back. */
class UpdateSettingsDomainTest {

    private fun legacy(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    @Test
    fun `a file that holds none of the choices hands over nothing`() {
        assertNull(UpdateSettingsDomain.imported(legacy("""{"locale":"de"}"""), current = null))
    }

    @Test
    fun `the choices are taken as the file holds them`() {
        val taken = UpdateSettingsDomain.imported(
            legacy("""{"launcherUpdates":"AtStart","updateChannel":"Beta","nightlyChannel":true,"mandatoryUpdatesEnabled":true}"""),
            current = null,
        )
        assertEquals(LauncherUpdateSettings(LauncherUpdateMode.AtStart, ReleaseChannel.Beta, nightlies = true, mandatory = true), taken)
    }

    @Test
    fun `a value this build does not know keeps the one it had`() {
        val taken = UpdateSettingsDomain.imported(legacy("""{"updateChannel":"Sideways","launcherUpdates":"Ask"}"""), current = null)
        assertEquals(LauncherUpdateSettings(mode = LauncherUpdateMode.Ask), taken)
    }

    @Test
    fun `the retired experimental switch left off keeps the floor off`() {
        val taken = UpdateSettingsDomain.imported(legacy("""{"experimentalFeaturesEnabled":false,"mandatoryUpdatesEnabled":true}"""), current = null)
        assertEquals(false, taken?.mandatory)
    }

    @Test
    fun `what the domain writes back is what it reads`() {
        val settings = LauncherUpdateSettings(LauncherUpdateMode.Ask, ReleaseChannel.Alpha, nightlies = true, mandatory = true)
        val written = JsonObject(UpdateSettingsDomain.mirrored(settings))
        assertEquals(settings, UpdateSettingsDomain.imported(written, current = null))
    }
}
