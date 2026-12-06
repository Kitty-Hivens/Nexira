package dev.hivens.settings.page

import dev.hivens.widget.api.widgets
import dev.hivens.i18n.api.Strings
import dev.hivens.pages.api.ScreenContribution
import dev.hivens.settings.page.api.SettingsPage
import dev.hivens.settings.page.api.SettingsPageApi
import dev.hivens.module.api.ModuleStrings
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** What the module brings: the settings' screen, the screen it contributes, the API it answers and their words. */
class SettingsPageModuleTest {

    @Test
    fun `the module brings the screen the pages draw the settings with, the slots the look's controls go in and none in the palette`() {
        val screen = assertNotNull(SettingsPageModule.widgets.all().values.singleOrNull())
        assertEquals("screen.${SettingsPage.Screen.value}", screen.kind.value)
        assertEquals(listOf("theme.link", "theme.daynight"), screen.slots.map { it.value })
        assertFalse(screen.removable)
    }

    @Test
    fun `the module answers the settings page's API under the API's own id and contributes its screen`() {
        assertEquals(SettingsPageApi.ID, SettingsPageModule.id)
        assertEquals(mapOf(SettingsPageApi.ID to SettingsPageApi.VERSION), SettingsPageModule.provides)
        assertEquals(setOf("dev.hivens.settings.page.api"), SettingsPageModule.apiPackages.getValue(SettingsPageApi.ID))
        val screen = SettingsPageModule.contributions.filterIsInstance<ScreenContribution>().single()
        assertEquals(SettingsPage.Screen.value, screen.id)
        assertEquals("settings.page.parts", SettingsPartsSource.id, "what the page is made from is a key of the module's own")
    }

    @Test
    fun `every category and the module's name and screen are named in every language it ships`() {
        ModuleStrings.SHIPPED_LANGUAGES.forEach { tag ->
            val words = assertNotNull(SettingsPageModule.strings.tables[tag], tag)
            listOf(SettingsPageModule.name, "screen.settings").forEach { key -> assertTrue(words[key].orEmpty().isNotBlank(), "$key in $tag") }
            val strings = TableStrings(words, tag)
            SettingsCategory.entries.forEach { category -> assertTrue(category.label(strings).isNotBlank(), "${category.name} in $tag") }
        }
    }

    /** The module's table for [language] as the language module would serve it, a missing key read as nothing. */
    private class TableStrings(private val table: Map<String, String>, override val language: String) : Strings {
        override val namespace: String = SettingsPageModule.ID
        override val locale: Locale = Locale.forLanguageTag(language)
        override fun text(key: String, vararg args: Any?): String = table[key].orEmpty()
        override fun has(key: String): Boolean = key in table
    }
}
