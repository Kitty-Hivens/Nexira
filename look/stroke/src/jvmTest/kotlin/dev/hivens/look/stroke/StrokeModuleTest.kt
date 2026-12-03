package dev.hivens.look.stroke

import dev.hivens.look.stroke.api.Stroke
import dev.hivens.look.stroke.api.StrokeApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StrokeModuleTest {

    @Test
    fun `the module brings the stroke axis under its API's id, named in every language it ships`() {
        assertEquals(StrokeApi.ID, StrokeModule.id)
        assertEquals(listOf<Any>(Stroke), StrokeModule.contributions)
        assertEquals(mapOf(StrokeApi.ID to StrokeApi.VERSION), StrokeModule.provides)
        assertEquals(mapOf(StrokeApi.ID to setOf("dev.hivens.look.stroke.api")), StrokeModule.apiPackages)
        assertEquals(setOf("en", "ru", "de", "ja"), StrokeModule.strings.tables.keys)
        assertTrue(StrokeModule.strings.tables.values.all { Stroke.label in it }, "the axis is named in every language the module ships")
    }
}
