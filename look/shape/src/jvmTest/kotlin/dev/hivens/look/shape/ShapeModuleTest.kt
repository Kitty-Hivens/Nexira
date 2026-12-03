package dev.hivens.look.shape

import dev.hivens.look.shape.api.Shape
import dev.hivens.look.shape.api.ShapeApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ShapeModuleTest {

    @Test
    fun `the module brings the shape axis under its API's id, named in every language it ships`() {
        assertEquals(ShapeApi.ID, ShapeModule.id)
        assertEquals(listOf<Any>(Shape), ShapeModule.contributions)
        assertEquals(mapOf(ShapeApi.ID to ShapeApi.VERSION), ShapeModule.provides)
        assertEquals(mapOf(ShapeApi.ID to setOf("dev.hivens.look.shape.api")), ShapeModule.apiPackages)
        assertEquals(setOf("en", "ru", "de", "ja"), ShapeModule.strings.tables.keys)
        assertTrue(ShapeModule.strings.tables.values.all { Shape.label in it }, "the axis is named in every language the module ships")
    }
}
