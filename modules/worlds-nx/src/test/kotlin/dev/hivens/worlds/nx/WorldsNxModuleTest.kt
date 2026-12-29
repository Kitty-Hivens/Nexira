package dev.hivens.worlds.nx

import dev.hivens.module.api.ModuleStrings
import dev.hivens.widget.api.widgets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The module brings its widget under the kind a page places it by, and names it in every language it ships. */
class WorldsNxModuleTest {

    @Test
    fun `the module brings the worlds of a pack`() {
        assertEquals(setOf("worlds.pack"), WorldsNxModule.widgets.all().keys.map { it.value }.toSet())
    }

    @Test
    fun `every language ships the same words, the labels of the widgets among them`() {
        val tables = WorldsNxModule.strings.tables
        assertEquals(ModuleStrings.SHIPPED_LANGUAGES.toSet(), tables.keys)
        assertEquals(1, tables.values.map { it.keys }.toSet().size, "a word is missing somewhere")
        val labels = WorldsNxModule.widgets.all().values.map { it.displayName } + WorldsNxModule.name
        tables.forEach { (language, table) -> labels.forEach { assertTrue(it in table, "no $language '$it'") } }
    }
}
