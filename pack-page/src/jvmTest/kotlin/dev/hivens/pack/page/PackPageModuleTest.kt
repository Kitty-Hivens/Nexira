package dev.hivens.pack.page

import dev.hivens.pack.page.api.PackPageApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** What the module brings: the pack page's API, under the API's own id, and its words. */
class PackPageModuleTest {

    @Test
    fun `the module answers the pack page's API under the API's own id`() {
        assertEquals(PackPageApi.ID, PackPageModule.id)
        assertEquals(mapOf(PackPageApi.ID to PackPageApi.VERSION), PackPageModule.provides)
        assertEquals(setOf("dev.hivens.pack.page.api"), PackPageModule.apiPackages.getValue(PackPageApi.ID))
    }

    @Test
    fun `the module is named in every language it ships`() {
        listOf("en", "ru", "de", "ja").forEach { tag ->
            val words = assertNotNull(PackPageModule.strings.tables[tag], tag)
            assertTrue(words[PackPageModule.name].orEmpty().isNotBlank(), tag)
        }
    }
}
