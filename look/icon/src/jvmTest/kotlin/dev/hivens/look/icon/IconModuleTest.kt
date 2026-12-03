package dev.hivens.look.icon

import dev.hivens.look.icon.api.Icon
import dev.hivens.look.icon.api.IconApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class IconModuleTest {

    @Test
    fun `the module brings the icon axis under its API's id, named in every language it ships`() {
        assertEquals(IconApi.ID, IconModule.id)
        assertEquals(listOf<Any>(Icon), IconModule.contributions)
        assertEquals(mapOf(IconApi.ID to IconApi.VERSION), IconModule.provides)
        assertEquals(mapOf(IconApi.ID to setOf("dev.hivens.look.icon.api")), IconModule.apiPackages)
        assertEquals(setOf("en", "ru", "de", "ja"), IconModule.strings.tables.keys)
        assertTrue(IconModule.strings.tables.values.all { Icon.label in it }, "the axis is named in every language the module ships")
    }
}
