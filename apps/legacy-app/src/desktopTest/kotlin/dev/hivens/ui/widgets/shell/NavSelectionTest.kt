package dev.hivens.ui.widgets.shell

import androidx.compose.runtime.Composable
import dev.hivens.ui.customization.CustomizationSettings
import dev.hivens.ui.customization.NavSelectionStyle
import dev.hivens.widget.api.WidgetDescriptor
import dev.hivens.widget.api.WidgetRegistry
import dev.hivens.widget.api.decodeProps
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.WidgetKind
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

/**
 * The left rail's selection is its own props, and a choice a build before them kept in the customization file stands
 * in for the fields its record says nothing of, in what it draws and in what the editor's panel shows alike.
 */
class NavSelectionTest {

    private val dotted = CustomizationSettings(navSelectionStyleWire = "Dot", navSelectionOutlineIcons = true)

    private fun rail(vararg own: Pair<String, JsonPrimitive>) = WidgetInstance(LEFT_RAIL, "rail", props = JsonObject(own.toMap()))

    @Test
    fun `a rail with nothing of its own draws the carried selection, and its own fields win field by field`() {
        assertEquals(
            NavSelection(style = NavSelectionStyle.Dot, outlineIcons = true),
            rail().withCarriedLook(dotted).decodeProps<ShellLeftRegionProps>().navSelection(),
        )
        assertEquals(
            NavSelection(style = NavSelectionStyle.Circle, outlineIcons = true),
            rail("navSelectionStyle" to JsonPrimitive("Circle")).withCarriedLook(dotted).decodeProps<ShellLeftRegionProps>().navSelection(),
        )
    }

    @Test
    fun `with no carried choice the rail draws its declared selection`() {
        assertEquals(NavSelection(), rail().withCarriedLook(CustomizationSettings()).decodeProps<ShellLeftRegionProps>().navSelection())
    }

    private class Descriptor(override val kind: WidgetKind) : WidgetDescriptor {
        override val displayName = kind.value
        override val removable = true
        override val defaultPropsJson = JsonObject(mapOf("navSelectionStyle" to JsonPrimitive("Pill"), "widthDp" to JsonPrimitive(0)))

        @Composable
        override fun Render(instance: WidgetInstance) = Unit
    }

    private val other = Descriptor(WidgetKind("nav.entry"))
    private val registry = object : WidgetRegistry {
        val all = listOf(Descriptor(LEFT_RAIL), other).associateBy { it.kind }
        override fun all(): Map<WidgetKind, WidgetDescriptor> = all
        override fun get(kind: WidgetKind): WidgetDescriptor? = all[kind]
    }

    @Test
    fun `the rail declares the carried selection as its defaults, so the panel shows what it draws and writes only what differs`() {
        val carried = withCarriedRailLook(registry, dotted)
        val defaults = carried[LEFT_RAIL]!!.defaultPropsJson
        assertEquals(JsonPrimitive("Dot"), defaults["navSelectionStyle"])
        assertEquals(JsonPrimitive(0), defaults["widthDp"], "the rail's other defaults stay its own")
        assertEquals(defaults, carried.all().getValue(LEFT_RAIL).defaultPropsJson)
        assertSame(other, carried[other.kind], "no other widget's defaults change")
        assertSame(registry, withCarriedRailLook(registry, CustomizationSettings()), "and with nothing carried the registry is as it was")
    }
}
