package dev.hivens.look.sound

import dev.hivens.look.sound.api.Sound
import dev.hivens.look.sound.api.SoundApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SoundModuleTest {

    @Test
    fun `the module brings the sound axis under its API's id, named in every language it ships`() {
        assertEquals(SoundApi.ID, SoundModule.id)
        assertEquals(listOf<Any>(Sound), SoundModule.contributions)
        assertEquals(mapOf(SoundApi.ID to SoundApi.VERSION), SoundModule.provides)
        assertEquals(mapOf(SoundApi.ID to setOf("dev.hivens.look.sound.api")), SoundModule.apiPackages)
        assertEquals(setOf("en", "ru", "de", "ja"), SoundModule.strings.tables.keys)
        assertTrue(SoundModule.strings.tables.values.all { Sound.label in it }, "the axis is named in every language the module ships")
    }
}
