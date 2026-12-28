package dev.hivens.launch

import dev.hivens.launch.api.LaunchDefaults
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

/** Whether memory adapts, taken over from the launcher's one settings file and kept there for a build from before. */
class LaunchSettingsDomainTest {

    private fun legacy(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    @Test
    fun `the choice made before the move is taken over, and a file with none of it says nothing`() {
        assertEquals(LaunchDefaults(adaptiveMemory = false), LaunchSettingsDomain.imported(legacy("""{"adaptiveMemoryEnabled":false}"""), null))
        assertEquals(LaunchDefaults(), LaunchSettingsDomain.imported(legacy("""{"adaptiveMemoryEnabled":true}"""), null))
        assertNull(LaunchSettingsDomain.imported(legacy("""{"locale":"ru"}"""), null))
    }

    @Test
    fun `what the former file never held is kept`() {
        val now = LaunchDefaults(memoryMb = 6144, jvmArgs = "-Dmine", fullScreen = true)
        assertEquals(now.copy(adaptiveMemory = false), LaunchSettingsDomain.imported(legacy("""{"adaptiveMemoryEnabled":false}"""), now))
    }

    @Test
    fun `the retired switch of experimental features had it off whatever it stored`() {
        listOf("""{"experimentalFeaturesEnabled":false}""", """{"experimentalFeaturesEnabled":false,"adaptiveMemoryEnabled":true}""")
            .forEach { assertEquals(false, LaunchSettingsDomain.imported(legacy(it), null)?.adaptiveMemory) }
    }

    @Test
    fun `an older build reads the choice where it was, and its own change is seen`() {
        val mirrored = LaunchSettingsDomain.mirrored(LaunchDefaults(memoryMb = 4096, adaptiveMemory = false))
        assertEquals(JsonPrimitive(false), mirrored["adaptiveMemoryEnabled"])
        assertEquals(setOf("adaptiveMemoryEnabled", "experimentalFeaturesEnabled"), mirrored.keys, "the rest was never there")
        assertNotEquals(mirrored["experimentalFeaturesEnabled"], legacy("""{"experimentalFeaturesEnabled":false}""")["experimentalFeaturesEnabled"])
    }
}
