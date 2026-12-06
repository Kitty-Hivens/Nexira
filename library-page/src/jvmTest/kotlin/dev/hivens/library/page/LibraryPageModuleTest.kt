package dev.hivens.library.page

import dev.hivens.widget.api.widgets
import dev.hivens.library.page.api.LibraryPage
import dev.hivens.library.page.api.LibraryPageApi
import dev.hivens.pages.api.ScreenContribution
import dev.hivens.widget.model.WidgetKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** What the module brings: the library's screen and the widget that draws it, the widgets in its slots, and its page API. */
class LibraryPageModuleTest {

    @Test
    fun `the module contributes the library's screen, drawn by its own widget with the header and the list in its slots`() {
        val screen = LibraryPageModule.contributions.filterIsInstance<ScreenContribution>().single()
        assertEquals(LibraryPage.Screen.value, screen.id)
        val widget = assertNotNull(LibraryPageModule.widgets[screen.kind])
        assertEquals(listOf("header", "body"), widget.slots.map { it.value })
        assertFalse(widget.removable)
        assertNotNull(LibraryPageModule.widgets[WidgetKind("library.header")])
        assertNotNull(LibraryPageModule.widgets[WidgetKind("library.body")])
    }

    @Test
    fun `the module answers the library's page API under the API's own id`() {
        assertEquals(LibraryPageApi.ID, LibraryPageModule.id)
        assertEquals(mapOf(LibraryPageApi.ID to LibraryPageApi.VERSION), LibraryPageModule.provides)
        assertEquals(setOf("dev.hivens.library.page.api"), LibraryPageModule.apiPackages.getValue(LibraryPageApi.ID))
    }

    @Test
    fun `the screen and the widgets are named in every language the module ships`() {
        val keys = listOf(LibraryPageModule.name, "screen.library", "widget.library.header", "widget.library.body")
        listOf("en", "ru", "de", "ja").forEach { tag ->
            val words = assertNotNull(LibraryPageModule.strings.tables[tag], tag)
            keys.forEach { assertTrue(words[it].orEmpty().isNotBlank(), "$it in $tag") }
        }
    }
}
