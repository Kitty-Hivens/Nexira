package dev.hivens.launch

import dev.hivens.launch.api.LaunchDefaults
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LaunchSettingsDomainTest {

    private fun legacy(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    @Test
    fun `a file that says nothing of it imports nothing`() {
        assertNull(LaunchSettingsDomain.imported(legacy("""{"locale":"de"}"""), current = null))
    }

    @Test
    fun `memory switched off before the move stays off, and the rest is kept`() {
        val had = LaunchDefaults(memoryMb = 4096)
        assertEquals(had.copy(memoryFollowsSessions = false), LaunchSettingsDomain.imported(legacy("""{"adaptiveMemoryEnabled":false}"""), current = had))
        assertEquals(false, LaunchSettingsDomain.imported(legacy("""{"experimentalFeaturesEnabled":false}"""), current = null)?.memoryFollowsSessions)
    }

    @Test
    fun `a game started offline before the move is started so after it`() {
        assertEquals(LaunchDefaults(offline = true), LaunchSettingsDomain.imported(legacy("""{"isOfflineMode":true}"""), current = null))
    }

    @Test
    fun `an older build reads the choice made here`() {
        for (value in listOf(LaunchDefaults(), LaunchDefaults(memoryFollowsSessions = false), LaunchDefaults(offline = true))) {
            assertEquals(value, LaunchSettingsDomain.imported(JsonObject(LaunchSettingsDomain.mirrored(value)), current = null))
        }
    }
}
