package dev.hivens.music

import dev.hivens.player.api.RepeatMode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MusicSettingsTest {

    private fun legacy(text: String) = Json.parseToJsonElement(text).jsonObject

    @Test
    fun `what the launcher kept in its one settings file is taken over, and written back for an older build`() {
        val old = legacy("""{"audioVolume":0.4,"audioQueue":["/a.flac","/b.flac"],"audioQueueIndex":1,"locale":"ru"}""")
        val taken = MusicSettingsDomain.imported(old, current = null)
        assertEquals(MusicSettings(volume = 0.4f, queue = listOf("/a.flac", "/b.flac"), index = 1), taken)
        assertEquals(taken, MusicSettingsDomain.imported(JsonObject(MusicSettingsDomain.mirrored(taken!!)), current = null))
    }

    @Test
    fun `an older build changes only what it knows of`() {
        val current = MusicSettings(volume = 0.4f, repeat = RepeatMode.Queue)
        assertEquals(current.copy(volume = 0.9f), MusicSettingsDomain.imported(legacy("""{"audioVolume":0.9}"""), current))
    }

    @Test
    fun `a settings file with nothing of the music in it is no settings`() {
        assertNull(MusicSettingsDomain.imported(legacy("""{"locale":"ru"}"""), current = null))
    }
}
