package dev.hivens.editor

import dev.hivens.widget.api.widgets
import dev.hivens.widget.api.InterfaceDocument
import dev.hivens.module.api.ModuleList
import dev.hivens.ui.layers.UiLayersApi
import dev.hivens.ui.nx.NxUi
import dev.hivens.widget.model.WidgetKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The editor as a module: its resident, what it requires of the host, and the words it ships for itself. */
class EditorModuleTest {

    @Test
    fun `its one widget is the resident, which arranging cannot take away`() {
        val resident = assertNotNull(EditorModule.widgets[WidgetKind("editor.arrange")])
        assertFalse(resident.removable, "arranging must not take away the way to arrange")
        assertEquals(setOf(WidgetKind("editor.arrange")), EditorModule.widgets.all().keys)
    }

    @Test
    fun `it requires the document, the module list, the components it draws with and the layers it draws over, and nothing of the launcher`() {
        assertEquals(setOf(NxUi.ID, UiLayersApi.ID, InterfaceDocument.API, ModuleList.API), EditorModule.requires.keys)
    }

    @Test
    fun `it ships its words in every language the launcher does, the same keys in each`() {
        val tables = EditorModule.strings.tables
        assertEquals(setOf("en", "ru", "de", "ja"), tables.keys)
        val keys = tables.getValue("en").keys
        assertTrue("widget.editor.arrange" in keys)
        tables.forEach { (tag, table) -> assertEquals(keys, table.keys, "the keys of $tag") }
    }
}
