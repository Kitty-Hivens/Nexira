package dev.hivens.about.page

import dev.hivens.widget.api.widgets
import dev.hivens.about.page.api.AboutPage
import dev.hivens.about.page.api.AboutPageApi
import dev.hivens.pages.api.ScreenContribution
import dev.hivens.module.api.ModuleStrings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** What the module brings: the page's screen and cards, the screen it contributes, the API it answers and their words. */
class AboutPageModuleTest {

    @Test
    fun `the module brings the screen the pages draw the about page with, its two slots and none in the palette`() {
        val screen = assertNotNull(AboutPageModule.widgets.all().values.singleOrNull { it.kind.value == "screen.${AboutPage.Screen.value}" })
        assertEquals(listOf("left", "right"), screen.slots.map { it.value })
        assertFalse(screen.removable)
        assertEquals(setOf("screen.about", "about.links.card", "about.system.card"), AboutPageModule.widgets.all().keys.map { it.value }.toSet())
    }

    @Test
    fun `the module answers the about page's API under the API's own id and contributes its screen`() {
        assertEquals(AboutPageApi.ID, AboutPageModule.id)
        assertEquals(mapOf(AboutPageApi.ID to AboutPageApi.VERSION), AboutPageModule.provides)
        assertEquals(setOf("dev.hivens.about.page.api"), AboutPageModule.apiPackages.getValue(AboutPageApi.ID))
        val screen = AboutPageModule.contributions.filterIsInstance<ScreenContribution>().single()
        assertEquals(AboutPage.Screen.value, screen.id)
        assertEquals("screen.about", screen.kind.value)
    }

    @Test
    fun `the module's name, its screen and every widget it brings are named in every language it ships`() {
        val keys = listOf(AboutPageModule.name, "screen.about") + AboutPageModule.widgets.all().values.filter { it.removable }.map { it.displayName }
        ModuleStrings.SHIPPED_LANGUAGES.forEach { tag ->
            val words = assertNotNull(AboutPageModule.strings.tables[tag], tag)
            keys.forEach { key -> assertTrue(words[key].orEmpty().isNotBlank(), "$key in $tag") }
        }
    }
}
