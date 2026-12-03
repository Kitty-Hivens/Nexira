package dev.hivens.look.surface

import dev.hivens.look.surface.api.Surface
import dev.hivens.look.surface.api.SurfaceApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SurfaceModuleTest {

    @Test
    fun `the module brings the surface axis under its API's id, named in every language it ships`() {
        assertEquals(SurfaceApi.ID, SurfaceModule.id)
        assertEquals(listOf<Any>(Surface), SurfaceModule.contributions)
        assertEquals(mapOf(SurfaceApi.ID to SurfaceApi.VERSION), SurfaceModule.provides)
        assertEquals(mapOf(SurfaceApi.ID to setOf("dev.hivens.look.surface.api")), SurfaceModule.apiPackages)
        assertEquals(setOf("en", "ru", "de", "ja"), SurfaceModule.strings.tables.keys)
        assertTrue(SurfaceModule.strings.tables.values.all { Surface.label in it }, "the axis is named in every language the module ships")
    }
}
