package dev.hivens.browse.page

import dev.hivens.widget.api.widgets
import dev.hivens.browse.page.api.BrowsePage
import dev.hivens.browse.page.api.BrowsePageApi
import dev.hivens.pages.api.ScreenContribution
import dev.hivens.widget.model.WidgetKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** What the module brings: the browse's screen and the widget that draws it, the widgets of its slots and rail, and its page API. */
class BrowsePageModuleTest {

    private val parts = listOf(
        "browse.search", "browse.results", "browse.installing", "browse.chips", "browse.scope",
        "browse.filter.version", "browse.filter.loader", "browse.filter.categories", "browse.filter.features",
        "browse.filter.resolutions", "browse.filter.performance", "browse.filter.environment", "browse.filter.license",
        "browse.filter.exclusions", "browse.filter.installed", "browse.filter.builtBy",
    )

    @Test
    fun `the module contributes the browse's screen, drawn by its own widget with the search and the results in its slots`() {
        val screen = BrowsePageModule.contributions.filterIsInstance<ScreenContribution>().single()
        assertEquals(BrowsePage.Screen.value, screen.id)
        val widget = assertNotNull(BrowsePageModule.widgets[screen.kind])
        assertEquals(listOf("header", "body"), widget.slots.map { it.value })
        assertFalse(widget.removable)
        assertEquals((parts + screen.kind.value).map(::WidgetKind).toSet(), BrowsePageModule.widgets.all().keys)
    }

    @Test
    fun `the module answers the browse's page API under the API's own id`() {
        assertEquals(BrowsePageApi.ID, BrowsePageModule.id)
        assertEquals(mapOf(BrowsePageApi.ID to BrowsePageApi.VERSION), BrowsePageModule.provides)
        assertEquals(setOf("dev.hivens.browse.page.api"), BrowsePageModule.apiPackages.getValue(BrowsePageApi.ID))
    }

    @Test
    fun `the screen and the widgets are named in every language the module ships`() {
        val keys = listOf(BrowsePageModule.name, "screen.browse") + parts.map { "widget.$it" }
        listOf("en", "ru", "de", "ja").forEach { tag ->
            val words = assertNotNull(BrowsePageModule.strings.tables[tag], tag)
            keys.forEach { assertTrue(words[it].orEmpty().isNotBlank(), "$it in $tag") }
        }
    }
}
