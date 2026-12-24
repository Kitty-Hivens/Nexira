package dev.hivens.rails

import dev.hivens.ui.nx.NxVerticalDivider
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import dev.hivens.ui.surface.NxSurface
import dev.hivens.widget.api.LocalArranging
import dev.hivens.widget.api.SlotRenderer
import dev.hivens.widget.api.rememberProps
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.widget.model.PropColor
import dev.hivens.widget.model.PropLabel
import dev.hivens.widget.model.PropRange
import dev.hivens.widget.model.SlotId
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import kotlinx.serialization.Serializable
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.pages.api.PagesKeys
import dev.hivens.rails.api.RailMark
import dev.hivens.rails.api.RailSelection
import dev.hivens.rails.api.RailsKeys
import dev.hivens.scope.ProvideScoped
import dev.hivens.ui.nx.rememberWindowEdges
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll

/**
 * Props for the LEFT region (the navigation rail). Like the right panel it renders its
 * own [NxSurface], as chrome: solid in the step above the page by default, glass when
 * the layout names an opacity under one.
 *
 * The last four say how the rail marks its active entry, which it hands the entries in
 * its slots ([RailsKeys.Selection]).
 */
@Serializable
data class ShellLeftRegionProps(
    @PropLabel("widget.appshell.region.widthDp") @PropRange(0.0, 600.0) val widthDp: Int = 0,
    @PropLabel("widget.appshell.region.showDivider") val showDivider: Boolean = false,
    @PropLabel("widget.appshell.region.collapsed") val collapsed: Boolean = false,
    @PropLabel("widget.appshell.region.opacityPct") @PropRange(-1.0, 100.0) val opacityPct: Int = -1,
    @PropLabel("widget.appshell.region.blurDp") @PropRange(0.0, 40.0) val blurDp: Int = 0,
    @PropLabel("widget.appshell.region.navSelectionStyle") val navSelectionStyle: RailMark = RailMark.Pill,
    @PropLabel("widget.appshell.region.navSelectionAccent") @PropColor val navSelectionAccent: String = "",
    @PropLabel("widget.appshell.region.navSelectionOutlineIcons") val navSelectionOutlineIcons: Boolean = true,
    @PropLabel("widget.appshell.region.navHoverHighlight") val navHoverHighlight: Boolean = true,
)

/** The rail's selection as its props say it. */
internal fun ShellLeftRegionProps.selection(): RailSelection =
    RailSelection(navSelectionStyle, navSelectionAccent, navSelectionOutlineIcons, navHoverHighlight)

// Shown for a collapsed LEFT rail while editing: thin but visible, so its edit
// chrome (the Tune, the only un-collapse path the left rail has in edit mode) stays
// hoverable. A fully-returned region leaves nothing to hover. The right rail dropped
// its strip: Ctrl+N reopens the right rail while editing, so it needs no hover target,
// and the strip only narrowed the editing canvas below its live width.
@Composable
private fun CollapsedRegionStrip() {
    NxSurface(
        SurfaceKind.Chrome, Modifier.width(22.dp).fillMaxHeight(), RectangleShape,
        opacity = 0.4f, blurDp = 0f,
    ) {}
}

/**
 * Left region: the navigation rail plus the divider that separates it from the
 * center. removable=false, because losing the rail would navigation-lock the launcher.
 *
 * The session is not a need: a document with no accounts module still navigates, and
 * the rail then has nobody to offer a sign-out for.
 */
@Widget(
    id = "appshell.region.left",
    enter = "none",
    displayName = "widget.appshell.region.left",
    removable = false,
    slots = ["top", "bottom"],
    propsClass = ShellLeftRegionProps::class,
    needs = ["nav.show"],
)
@Composable
fun ShellLeftRegion(instance: WidgetInstance) {
    val props = instance.rememberProps<ShellLeftRegionProps>()
    if (props.collapsed) {
        if (LocalArranging.current) CollapsedRegionStrip()
        return
    }
    // No rail where no module shows pages: its entries lead to screens, and there would be none to lead to.
    rememberScopedCommand(PagesKeys.Show) ?: return
    Row(Modifier.fillMaxHeight()) {
        // The width lands on the rail, not on the row that also holds the divider.
        // On the row, the surface took whatever the divider left, so a named width
        // came out a hairline short whenever the divider was on.
        //
        // No name means [NAV_RAIL_DEFAULT_WIDTH], the same answer the right rail
        // gives. It used to mean a weight of the row, and a weight inside a row that
        // is itself measured at its contents is the whole row: setting the width
        // back to zero swallowed the window, and took the panel that could undo it
        // with it. Its contents are no answer either, since the rail's slots fill
        // whatever width they are offered so the items centre in it.
        val edge = rememberWindowEdges()
        val railWidth = Modifier.width((if (props.widthDp > 0) props.widthDp.dp else NAV_RAIL_DEFAULT_WIDTH) + edge.start)
        // The rail is chrome, solid unless the layout says otherwise. The divider
        // stays OUTSIDE the surface so the body covers exactly the rail.
        NxSurface(
            SurfaceKind.Chrome, railWidth.fillMaxHeight(), RectangleShape,
            opacity = props.opacityPct.regionOpacity(), blurDp = props.blurDp.toFloat(),
        ) {
            ProvideScoped(RailsKeys.Selection, props.selection()) {
                RailEntries(instance, Modifier.fillMaxSize().padding(start = edge.start, bottom = edge.bottom))
            }
        }
        if (props.showDivider) NxVerticalDivider(Modifier.fillMaxHeight(), color = NxInk.line)
    }
}

/**
 * The nav rail's width when nothing overrides it.
 *
 * Mirrors what the bundled layout stores, so a graph that lost the prop draws the
 * rail it always drew rather than a rail of some other size.
 */
val NAV_RAIL_DEFAULT_WIDTH = 65.dp

/** What the rail holds: `top` from the top and `bottom` from the bottom, on the plane the region draws. */
@Composable
private fun RailEntries(instance: WidgetInstance, modifier: Modifier) {
    Column(
        modifier            = modifier.fillMaxHeight().padding(vertical = 4.dp).selectableGroup(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Items sit flush (spacing 0) so the rail is one column of clickable entries
        // with no dead gap between them: an entry is taller than its icon,
        // and the room around it is the entry's own. No leading spacer for
        // the same reason, and fillMaxWidth keeps the entries centred.
        // Scrolls when the window is shorter than the rail's content, which a phone held
        // sideways is: the bottom group was cut off with no way to reach it. When it fits,
        // the minimum height keeps the top group up and the bottom group down as before.
        BoxWithConstraints(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                SlotRenderer(instance, SlotId("top"), Modifier.fillMaxWidth(), spacing = 0.dp)
                Column(Modifier.fillMaxWidth()) {
                    SlotRenderer(instance, SlotId("bottom"), Modifier.fillMaxWidth(), spacing = 0.dp)
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}
