package dev.hivens.look.cursor

import dev.hivens.look.cursor.api.Cursor
import dev.hivens.look.cursor.api.CursorApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CursorModuleTest {

    @Test
    fun `the module brings the cursor axis under its API's id, named in every language it ships`() {
        assertEquals(CursorApi.ID, CursorModule.id)
        assertEquals(listOf<Any>(Cursor), CursorModule.contributions)
        assertEquals(mapOf(CursorApi.ID to CursorApi.VERSION), CursorModule.provides)
        assertEquals(mapOf(CursorApi.ID to setOf("dev.hivens.look.cursor.api")), CursorModule.apiPackages)
        assertEquals(setOf("en", "ru", "de", "ja"), CursorModule.strings.tables.keys)
        assertTrue(CursorModule.strings.tables.values.all { Cursor.label in it }, "the axis is named in every language the module ships")
    }
}
