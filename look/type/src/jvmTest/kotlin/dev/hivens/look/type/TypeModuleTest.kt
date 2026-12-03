package dev.hivens.look.type

import dev.hivens.look.type.api.Type
import dev.hivens.look.type.api.TypeApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TypeModuleTest {

    @Test
    fun `the module brings the type axis under its API's id, named in every language it ships`() {
        assertEquals(TypeApi.ID, TypeModule.id)
        assertEquals(listOf<Any>(Type), TypeModule.contributions)
        assertEquals(mapOf(TypeApi.ID to TypeApi.VERSION), TypeModule.provides)
        assertEquals(mapOf(TypeApi.ID to setOf("dev.hivens.look.type.api")), TypeModule.apiPackages)
        assertEquals(setOf("en", "ru", "de", "ja"), TypeModule.strings.tables.keys)
        assertTrue(TypeModule.strings.tables.values.all { Type.label in it }, "the axis is named in every language the module ships")
    }
}
