package dev.hivens.ui.layers

import dev.hivens.module.ApiVersion
import dev.hivens.module.api.ModuleStrings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What this module publishes, and that a jar naming it is told the truth about the version. */
class UiLayersApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.uiLayersApi")) { "the build did not pass nexira.uiLayersApi" }
        assertEquals(UiLayersApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `the module publishes its own package under its own id, and nothing else`() {
        assertEquals(mapOf(UiLayersApi.ID to UiLayersApi.VERSION), UiLayersModule.provides)
        assertEquals(mapOf(UiLayersApi.ID to setOf("dev.hivens.ui.layers")), UiLayersModule.apiPackages)
        assertEquals(UiLayersApi.ID, UiLayersModule.id)
    }

    @Test
    fun `it carries nothing but the library`() {
        assertTrue(UiLayersModule.contributions.isEmpty(), "a library module answers no key and brings no widget")
        assertTrue(UiLayersModule.requires.isEmpty(), "and nothing has to be there for it")
    }

    @Test
    fun `the name it shows is a word it ships`() {
        val words = UiLayersModule.strings.tables
        assertEquals(ModuleStrings.SHIPPED_LANGUAGES.toSet(), words.keys, "a module ships the launcher's languages")
        words.forEach { (tag, table) -> assertTrue(UiLayersModule.name in table, "$tag has no entry for ${UiLayersModule.name}") }
    }
}
