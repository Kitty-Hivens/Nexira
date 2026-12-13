package dev.hivens.notices.nx

import dev.hivens.widget.api.widgets
import dev.hivens.module.api.ModuleStrings
import dev.hivens.widget.model.WidgetKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The module brings the stack and the history, and names them in its own words in every language it ships. */
class NoticesNxModuleTest {

    @Test
    fun `the module brings the stack and the history`() {
        val kinds = NoticesNxModule.widgets.all().keys.map { it.value }.toSet()
        assertEquals(setOf("notifications.stack", "notifications.history"), kinds)
    }

    @Test
    fun `every label of its widgets is in its own words, in each shipped language`() {
        val tables = NoticesNxModule.strings.tables
        assertEquals(ModuleStrings.SHIPPED_LANGUAGES.toSet(), tables.keys)
        for (kind in listOf("notifications.stack", "notifications.history")) {
            val label = assertNotNull(NoticesNxModule.widgets[WidgetKind(kind)]).displayName
            tables.forEach { (language, table) -> assertTrue(label in table, "$kind has no $language label '$label'") }
        }
        tables.forEach { (language, table) -> assertTrue(NoticesNxModule.name in table, "no $language name") }
    }
}
