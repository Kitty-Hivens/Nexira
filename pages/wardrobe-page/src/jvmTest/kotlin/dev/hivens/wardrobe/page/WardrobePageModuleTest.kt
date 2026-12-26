package dev.hivens.wardrobe.page

import dev.hivens.widget.api.widgets
import dev.hivens.pages.api.ScreenContribution
import dev.hivens.wardrobe.api.WardrobeApi
import dev.hivens.wardrobe.page.api.WardrobePage
import dev.hivens.wardrobe.page.api.WardrobePageApi
import dev.hivens.scope.KeyContribution
import dev.hivens.module.api.ModuleStrings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** What the module brings: the wardrobe's screen, the screen it contributes, the API it answers and their words. */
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
        val screen = WardrobePageModule.contributions.filterIsInstance<ScreenContribution>().single()
        assertEquals(WardrobePage.Screen.value, screen.id)
        assertEquals("screen.wardrobe", screen.kind.value)
    }

    @Test
    fun `the skins are the wardrobe's, which the module requires and brings no keys of its own beside`() {
        assertTrue(WardrobeApi.ID in WardrobePageModule.requires)
        assertTrue(WardrobePageModule.contributions.none { it is KeyContribution })
    }

    @Test
    fun `the module's name and its screen are named in every language it ships`() {
        ModuleStrings.SHIPPED_LANGUAGES.forEach { tag ->
            val words = assertNotNull(WardrobePageModule.strings.tables[tag], tag)
            listOf(WardrobePageModule.name, "screen.wardrobe").forEach { key -> assertTrue(words[key].orEmpty().isNotBlank(), "$key in $tag") }
        }
    }

    /** A skin as large as 4096 is taken, and one over that is refused for the same reason as one of an odd size. */
    @Test
    fun `the refusal of a size names every size that is taken`() {
        ModuleStrings.SHIPPED_LANGUAGES.forEach { tag ->
            val line = assertNotNull(WardrobePageModule.strings.tables[tag], tag)["uploadFailedWrongSize"].orEmpty()
            listOf("64x64", "64x32", "4096x4096").forEach { size -> assertTrue(size in line, "$size in $tag") }
        }
    }
}
