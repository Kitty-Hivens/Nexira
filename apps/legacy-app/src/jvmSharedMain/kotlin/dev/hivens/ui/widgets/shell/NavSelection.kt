package dev.hivens.ui.widgets.shell

import androidx.compose.runtime.staticCompositionLocalOf
import dev.hivens.ui.customization.CustomizationSettings
import dev.hivens.ui.customization.NavSelectionStyle
import dev.hivens.widget.api.WidgetDescriptor
import dev.hivens.widget.api.WidgetRegistry
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.WidgetKind
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * How the rail marks its active entry, as its own props say: what it hands the entries drawn in its slots
 * ([LocalNavSelection]). [accent] is a hex colour, empty for the theme's lead.
 */
data class NavSelection(
    val style: NavSelectionStyle = NavSelectionStyle.Pill,
    val accent: String = "",
    val outlineIcons: Boolean = true,
    val hoverHighlight: Boolean = true,
)

/** The selection of the rail an entry is drawn in, the default where no rail is around it. */
val LocalNavSelection = staticCompositionLocalOf { NavSelection() }

/** The left rail's selection as its props say it. */
internal fun ShellLeftRegionProps.navSelection(): NavSelection =
    NavSelection(navSelectionStyle, navSelectionAccent, navSelectionOutlineIcons, navHoverHighlight)

/**
 * The left rail's props of its selection as [this], what a build before the rail kept them left in its customization
 * file, has them. They are the rail's defaults, which its own props replace field by field, so a person who chose a
 * selection before keeps it whether their document is their own or the standard one, and a field put back to it drops
 * out of the record like any other. Whether the idle icons are outlines is not carried: the file wrote down the filled
 * ones for everybody, chosen or not.
 */
fun CustomizationSettings.railProps(): JsonObject = JsonObject(
    mapOf(
        "navSelectionStyle" to JsonPrimitive(navSelectionStyle.name),
        "navSelectionAccent" to JsonPrimitive(navSelectionAccent.orEmpty()),
        "navHoverHighlight" to JsonPrimitive(navHoverHighlight),
    ),
)

/** The rail [this] is, with [carried]'s selection where its own record says nothing of one, see [railProps]. */
internal fun WidgetInstance.withCarriedLook(carried: CustomizationSettings): WidgetInstance = copy(props = JsonObject(carried.railProps() + props))

/** The left rail's kind. */
val LEFT_RAIL: WidgetKind = WidgetKind("appshell.region.left")

/**
 * [registry] with the left rail declaring [carried] as the defaults of its selection, see [railProps], so the editor's
 * panel shows what the rail draws and writes only what differs from it.
 */
fun withCarriedRailLook(registry: WidgetRegistry, carried: CustomizationSettings): WidgetRegistry {
    val defaults = carried.railProps()
    if (defaults == CustomizationSettings().railProps()) return registry
    return object : WidgetRegistry by registry {
        override fun all(): Map<WidgetKind, WidgetDescriptor> = registry.all().mapValues { (kind, descriptor) -> carriedIn(kind, descriptor, defaults) }

        override fun get(kind: WidgetKind): WidgetDescriptor? = registry[kind]?.let { carriedIn(kind, it, defaults) }
    }
}

private fun carriedIn(kind: WidgetKind, descriptor: WidgetDescriptor, defaults: JsonObject): WidgetDescriptor =
    if (kind != LEFT_RAIL) descriptor else object : WidgetDescriptor by descriptor {
        override val defaultPropsJson: JsonObject get() = JsonObject(descriptor.defaultPropsJson + defaults)
    }
