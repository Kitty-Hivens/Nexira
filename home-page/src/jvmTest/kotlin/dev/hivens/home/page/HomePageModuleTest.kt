package dev.hivens.home.page

import dev.hivens.widget.api.widgets
import dev.hivens.home.page.api.HomePage
import dev.hivens.home.page.api.HomePageApi
import dev.hivens.pages.api.ScreenContribution
import dev.hivens.widget.model.WidgetKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** What the module brings: the home's screen and the widget that draws it, the widgets the home is made of, and its page API. */
class HomePageModuleTest {

    private val homeWidgets = listOf(
        "home.new.welcome", "home.new.recent", "home.new.quicklaunch", "home.new.hero", "home.new.whatsnew",
        "home.new.continue", "home.new.packlist", "home.new.spines", "home.new.time", "home.new.launchbutton",
    )

    @Test
    fun `the module contributes the home's screen, drawn by its own widget with one slot for what the home is made of`() {
        val screen = HomePageModule.contributions.filterIsInstance<ScreenContribution>().single()
        assertEquals(HomePage.Screen.value, screen.id)
        val widget = assertNotNull(HomePageModule.widgets[screen.kind])
        assertEquals(listOf("main"), widget.slots.map { it.value })
        assertFalse(widget.removable)
        assertEquals(homeWidgets.toSet() + screen.kind.value, HomePageModule.widgets.all().keys.map { it.value }.toSet())
    }

    @Test
    fun `the module answers the home page's API under the API's own id`() {
        assertEquals(HomePageApi.ID, HomePageModule.id)
        assertEquals(mapOf(HomePageApi.ID to HomePageApi.VERSION), HomePageModule.provides)
        assertEquals(setOf("dev.hivens.home.page.api"), HomePageModule.apiPackages.getValue(HomePageApi.ID))
    }

    @Test
    fun `the screen and the widgets are named in every language the module ships`() {
        val keys = listOf(HomePageModule.name, "screen.home") + homeWidgets.map { "widget.$it" }
        listOf("en", "ru", "de", "ja").forEach { tag ->
            val words = assertNotNull(HomePageModule.strings.tables[tag], tag)
            keys.forEach { assertTrue(words[it].orEmpty().isNotBlank(), "$it in $tag") }
        }
        assertNotNull(HomePageModule.widgets[WidgetKind("home.new.launchbutton")])
    }
}
