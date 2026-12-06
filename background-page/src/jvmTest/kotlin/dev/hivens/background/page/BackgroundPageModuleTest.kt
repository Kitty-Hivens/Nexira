package dev.hivens.background.page

import dev.hivens.widget.api.widgets
import dev.hivens.background.page.api.BackgroundPage
import dev.hivens.background.page.api.BackgroundPageApi
import dev.hivens.pages.api.ScreenContribution
import dev.hivens.module.api.ModuleStrings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** What the module brings: the appearance page's screen and the wallpaper's controls, the screen it contributes, the API it answers and their words. */
class BackgroundPageModuleTest {

    @Test
    fun `the module brings the screen the pages draw the appearance page with, with a slot for the host's screen effects`() {
        val screen = assertNotNull(BackgroundPageModule.widgets.all().values.singleOrNull { it.kind.value == "screen.${BackgroundPage.Screen.value}" })
        assertEquals(listOf("controls", "theme", "theme.link", "motion", "effects"), screen.slots.map { it.value })
        assertFalse(screen.removable)
    }

    @Test
    fun `the module brings every control of the wallpaper but its sound, which reads what the host decodes`() {
        val controls = BackgroundPageModule.widgets.all().keys.map { it.value }.filter { it.startsWith("bg.") }.toSet()
        assertEquals(
            setOf(
                "bg.enable.toggle", "bg.image.picker", "bg.scale.mode", "bg.position.x", "bg.position.y", "bg.fx.blur", "bg.fx.darken",
                "bg.fx.opacity", "bg.fx.saturation", "bg.fx.parallax", "bg.fx.vignette", "bg.fx.animspeed", "bg.loop.mode", "bg.tint", "bg.reset",
            ),
            controls,
        )
    }

    @Test
    fun `the module answers the background page's API under the API's own id and contributes its screen`() {
        assertEquals(BackgroundPageApi.ID, BackgroundPageModule.id)
        assertEquals(mapOf(BackgroundPageApi.ID to BackgroundPageApi.VERSION), BackgroundPageModule.provides)
        assertEquals(setOf("dev.hivens.background.page.api"), BackgroundPageModule.apiPackages.getValue(BackgroundPageApi.ID))
        val screen = BackgroundPageModule.contributions.filterIsInstance<ScreenContribution>().single()
        assertEquals(BackgroundPage.Screen.value, screen.id)
        assertEquals("screen.background", screen.kind.value)
    }

    @Test
    fun `the module's name, its screen and every widget it brings are named in every language it ships`() {
        val keys = listOf(BackgroundPageModule.name, "screen.background") +
            BackgroundPageModule.widgets.all().values.filter { it.removable }.map { it.displayName }
        ModuleStrings.SHIPPED_LANGUAGES.forEach { tag ->
            val words = assertNotNull(BackgroundPageModule.strings.tables[tag], tag)
            keys.forEach { key -> assertTrue(words[key].orEmpty().isNotBlank(), "$key in $tag") }
        }
    }
}
