package dev.hivens.look.timing

import dev.hivens.look.timing.api.Timing
import dev.hivens.look.timing.api.TimingApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TimingModuleTest {

    @Test
    fun `the module brings the timing axis under its API's id, named in every language it ships`() {
        assertEquals(TimingApi.ID, TimingModule.id)
        assertEquals(listOf<Any>(Timing), TimingModule.contributions)
        assertEquals(mapOf(TimingApi.ID to TimingApi.VERSION), TimingModule.provides)
        assertEquals(mapOf(TimingApi.ID to setOf("dev.hivens.look.timing.api")), TimingModule.apiPackages)
        assertEquals(setOf("en", "ru", "de", "ja"), TimingModule.strings.tables.keys)
        assertTrue(TimingModule.strings.tables.values.all { Timing.label in it }, "the axis is named in every language the module ships")
    }
}
