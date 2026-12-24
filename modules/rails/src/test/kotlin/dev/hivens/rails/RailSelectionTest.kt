package dev.hivens.rails

import dev.hivens.rails.api.RailMark
import dev.hivens.rails.api.RailSelection
import dev.hivens.ui.nx.NxRailMark
import dev.hivens.widget.api.decodeProps
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.WidgetKind
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

/** The left rail's selection is its own props. */
class RailSelectionTest {

    private fun selection(vararg own: Pair<String, JsonPrimitive>) =
        WidgetInstance(WidgetKind("appshell.region.left"), "rail", props = JsonObject(own.toMap())).decodeProps<ShellLeftRegionProps>().selection()

    @Test
    fun `a rail with nothing of its own draws the declared selection`() {
        assertEquals(RailSelection(), selection())
    }

    @Test
    fun `what the record says is drawn, field by field`() {
        assertEquals(
            RailSelection(mark = RailMark.Dot, hoverHighlight = false),
            selection("navSelectionStyle" to JsonPrimitive("Dot"), "navHoverHighlight" to JsonPrimitive(false)),
        )
    }

    @Test
    fun `the kit draws every mark there is`() {
        assertEquals(RailMark.entries.map { it.name }, NxRailMark.entries.map { it.name })
    }
}
