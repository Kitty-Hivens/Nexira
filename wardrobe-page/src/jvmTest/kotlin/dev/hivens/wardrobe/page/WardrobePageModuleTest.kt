package dev.hivens.wardrobe.page

import dev.hivens.widget.api.widgets
import dev.hivens.module.api.HostApis
import dev.hivens.pages.api.ScreenContribution
import dev.hivens.wardrobe.page.api.WardrobePage
import dev.hivens.wardrobe.page.api.WardrobePageApi
import dev.hivens.scope.KeyContribution
import dev.hivens.module.api.ModuleStrings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** What the module brings: the wardrobe's screen, the skins as its own key, the screen it contributes, the API it answers and their words. */
class WardrobePageModuleTest {

    @Test
    fun `the module brings the screen the pages draw the wardrobe with, and none in the palette`() {
        val screen = assertNotNull(WardrobePageModule.widgets.all().values.singleOrNull())
        assertEquals("screen.${WardrobePage.Screen.value}", screen.kind.value)
        assertFalse(screen.removable)
    }

    @Test
    fun `the module answers the wardrobe page's API under the API's own id and contributes its screen`() {
        assertEquals(WardrobePageApi.ID, WardrobePageModule.id)
        assertEquals(mapOf(WardrobePageApi.ID to WardrobePageApi.VERSION), WardrobePageModule.provides)
        assertEquals(setOf("dev.hivens.wardrobe.page.api"), WardrobePageModule.apiPackages.getValue(WardrobePageApi.ID))
        val screen = WardrobePageModule.contributions.filterIsInstance<ScreenContribution>().single()
        assertEquals(WardrobePage.Screen.value, screen.id)
        assertEquals("screen.wardrobe", screen.kind.value)
    }

    @Test
    fun `the skins are made from what the host offers under its engine and sign-in APIs, which the module requires`() {
        assertTrue(HostApis.ENGINE in WardrobePageModule.requires)
        assertTrue(HostApis.AUTH in WardrobePageModule.requires)
        assertEquals(listOf(WardrobeKeys), WardrobePageModule.contributions.filterIsInstance<KeyContribution>())
        assertEquals("wardrobe.page.skins", WardrobeSkinsSource.id, "a key of the module's own, which no API names")
    }

    @Test
    fun `the module's name and its screen are named in every language it ships`() {
        ModuleStrings.SHIPPED_LANGUAGES.forEach { tag ->
            val words = assertNotNull(WardrobePageModule.strings.tables[tag], tag)
            listOf(WardrobePageModule.name, "screen.wardrobe").forEach { key -> assertTrue(words[key].orEmpty().isNotBlank(), "$key in $tag") }
        }
    }
}
