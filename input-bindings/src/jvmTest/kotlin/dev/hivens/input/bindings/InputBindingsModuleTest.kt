package dev.hivens.input.bindings

import dev.hivens.widget.api.widgets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What the module brings: its widget, able to build what the editor and the document ask of it, named in its own words. */
class InputBindingsModuleTest {

    @Test
    fun `the module brings the input bindings, which need the window's input`() {
        val widget = InputBindingsModule.widgets.all().values.single()
        assertEquals("input.bindings", widget.kind.value)
        assertEquals(listOf("window.input"), widget.needs)
    }

    @Test
    fun `the widget builds its props and their default, and is named in the module's words`() {
        val english = InputBindingsModule.strings.tables.getValue("en")
        InputBindingsModule.widgets.all().values.forEach { widget ->
            widget.defaultSurface
            widget.defaultPropsJson
            assertTrue(widget.displayName in english, "${widget.kind.value} is named by ${widget.displayName}")
        }
    }
}
