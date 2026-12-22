package dev.hivens.library.page

import dev.hivens.pages.api.ScreenContribution
import dev.hivens.widget.api.widgets
import dev.hivens.widget.model.WidgetKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** What the module brings: the list of every pack as a widget, and no page. */
class LibraryPageModuleTest {

    @Test
    fun `the module brings the packs as a widget under the id saved documents name, and no screen`() {
        assertEquals("nexira.library.page", LibraryPageModule.id)
        assertNotNull(LibraryPageModule.widgets[WidgetKind("library.packs")])
        assertTrue(LibraryPageModule.contributions.none { it is ScreenContribution })
    }

    @Test
    fun `the widget and the orders are named in every language the module ships`() {
        val keys = listOf(LibraryPageModule.name, "widget.library.packs") + PackOrder.entries.map { it.label }
        listOf("en", "ru", "de", "ja").forEach { tag ->
            val words = assertNotNull(LibraryPageModule.strings.tables[tag], tag)
            keys.forEach { assertTrue(words[it].orEmpty().isNotBlank(), "$it in $tag") }
        }
    }
}
