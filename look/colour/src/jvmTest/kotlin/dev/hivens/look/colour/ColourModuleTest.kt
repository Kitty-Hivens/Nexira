package dev.hivens.look.colour

import dev.hivens.look.colour.api.Colour
import dev.hivens.look.colour.api.ColourApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ColourModuleTest {

    @Test
    fun `the module brings the colour axis under its API's id, named in every language it ships`() {
        assertEquals(ColourApi.ID, ColourModule.id)
        assertEquals(listOf<Any>(Colour), ColourModule.contributions)
        assertEquals(mapOf(ColourApi.ID to ColourApi.VERSION), ColourModule.provides)
        assertEquals(mapOf(ColourApi.ID to setOf("dev.hivens.look.colour.api")), ColourModule.apiPackages)
        assertEquals(setOf("en", "ru", "de", "ja"), ColourModule.strings.tables.keys)
        assertTrue(ColourModule.strings.tables.values.all { Colour.label in it }, "the axis is named in every language the module ships")
    }
}
