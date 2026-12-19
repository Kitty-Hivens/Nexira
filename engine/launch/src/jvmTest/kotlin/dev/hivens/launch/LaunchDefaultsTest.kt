package dev.hivens.launch

import dev.hivens.launch.api.LaunchDefaults
import dev.hivens.packs.api.InstanceRuntime
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LaunchDefaultsTest {

    private val defaults = LaunchDefaults(memoryMb = 6144, jvmArgs = "-XX:+UseZGC", fullScreen = true, windowWidth = 1280, windowHeight = 720)

    /** As a build from before the defaults wrote it: every field spelled out, also those nobody touched. */
    private fun written(changes: String = "{}"): InstanceRuntime {
        val untouched = """{"javaPath":null,"jvmArgs":null,"earlyLoadingScreen":null,"memoryMb":0,"fixedMemory":false,"windowWidth":925,"windowHeight":530,"fullScreen":false,"windowSizeOverride":false}"""
        val fields = Json.parseToJsonElement(untouched).jsonObject + Json.parseToJsonElement(changes).jsonObject
        return Json.decodeFromJsonElement(JsonObject(fields))
    }

    @Test
    fun `a pack nobody has touched takes every default`() {
        val launched = written().filledFrom(defaults)
        assertEquals(6144, launched.memoryMb)
        assertTrue(launched.fixedMemory)
        assertEquals("-XX:+UseZGC", launched.jvmArgs)
        assertTrue(launched.fullScreen)
        assertTrue(launched.windowSizeOverride)
        assertEquals(1280 to 720, launched.windowWidth to launched.windowHeight)
    }

    @Test
    fun `with no defaults set every record launches as it did`() {
        listOf(written(), written("""{"memoryMb":4096,"fixedMemory":true}"""), written("""{"fullScreen":true}"""), written("""{"windowSizeOverride":true,"windowWidth":800}"""))
            .forEach { assertEquals(it, it.filledFrom(LaunchDefaults())) }
    }

    @Test
    fun `what an older record sets stays the pack's own`() {
        val record = written("""{"memoryMb":4096,"fixedMemory":true,"jvmArgs":"-Dmine","windowSizeOverride":true}""")
        assertEquals(record, record.filledFrom(defaults))
    }

    @Test
    fun `a pack can go back to automatic memory and a plain window over the defaults`() {
        val launched = InstanceRuntime(ownMemory = true, ownWindow = true, jvmArgs = "").filledFrom(defaults)
        assertFalse(launched.fixedMemory)
        assertFalse(launched.fullScreen)
        assertFalse(launched.windowSizeOverride)
        assertEquals("", launched.jvmArgs)
    }

    @Test
    fun `half a window size is none`() {
        assertFalse(InstanceRuntime().filledFrom(LaunchDefaults(windowWidth = 1280)).windowSizeOverride)
        assertNull(InstanceRuntime().filledFrom(LaunchDefaults()).jvmArgs)
    }
}
