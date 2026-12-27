package dev.hivens.activity.nx

import androidx.compose.ui.unit.dp
import dev.hivens.module.api.ModuleStrings
import dev.hivens.ui.nx.FloatingRoom
import dev.hivens.widget.api.widgets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The module brings its two widgets under the kinds saved documents name, and names them in every language it ships. */
class ActivityNxModuleTest {

    @Test
    fun `the module brings the object over the window and the card`() {
        assertEquals(setOf("appshell.activity.pill", "home.new.progress"), ActivityNxModule.widgets.all().keys.map { it.value }.toSet())
    }

    @Test
    fun `the room a list leaves under its last row holds the object as it comes`() {
        assertTrue(PillProps().heightDp.dp + LIFT < FloatingRoom)
    }

    @Test
    fun `every language ships the same words, the labels of the widgets among them`() {
        val tables = ActivityNxModule.strings.tables
        assertEquals(ModuleStrings.SHIPPED_LANGUAGES.toSet(), tables.keys)
        assertEquals(1, tables.values.map { it.keys }.toSet().size, "a word is missing somewhere")
        val labels = ActivityNxModule.widgets.all().values.map { it.displayName } + ActivityNxModule.name
        tables.forEach { (language, table) -> labels.forEach { assertTrue(it in table, "no $language '$it'") } }
    }
}
