package dev.hivens.title.bar

import dev.hivens.app.information.api.AppInformation
import dev.hivens.ui.nx.rememberMarkPainter
import dev.hivens.window.api.WindowChrome
import dev.hivens.window.api.WindowAllows
import dev.hivens.window.api.FrameRole
import dev.hivens.platform.api.WindowVisibility
import dev.hivens.system.api.HostSystemKeys
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.CornerSize
import dev.hivens.ui.nx.NxVerticalDivider
import dev.hivens.ui.theme.NxShapes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import dev.hivens.ui.nx.NxIconButton
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.surface.NxSurface
import dev.hivens.widget.api.LocalArranging
import dev.hivens.widget.api.SlotRenderer
import dev.hivens.widget.api.rememberProps
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.widget.model.PropLabel
import dev.hivens.widget.model.PropRange
import dev.hivens.widget.model.SlotId
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.widgets
import kotlinx.serialization.Serializable
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.rails.api.RailsKeys
import dev.hivens.scope.rememberScopedAction
import dev.hivens.ui.nx.rememberWindowEdges

/** Bar silhouette. Hug = flush to the edge; Float = inset, rounded, detached;
 *  Rect = flush, square. (Vocabulary mirrors the Hyprland/Quickshell bar.) */
@Serializable
enum class CornerStyle { Hug, Float, Rect }

/** How the bar's clusters are separated. Pills = each cluster its own frosted
 *  surface; LineSeparated = one surface with hairline dividers. */
@Serializable
enum class GroupStyle { Pills, LineSeparated }

@Serializable
data class ShellTopRegionProps(
    @PropLabel("widget.appshell.topbar.heightDp") @PropRange(36.0, 72.0) val heightDp: Int = 44,
    @PropLabel("widget.appshell.topbar.cornerStyle") val cornerStyle: CornerStyle = CornerStyle.Rect,
    @PropLabel("widget.appshell.topbar.groupStyle") val groupStyle: GroupStyle = GroupStyle.LineSeparated,
    @PropLabel("widget.appshell.topbar.opacityPct") @PropRange(-1.0, 100.0) val opacityPct: Int = -1,
    @PropLabel("widget.appshell.topbar.blurDp") @PropRange(0.0, 40.0) val blurDp: Int = 0,
    @PropLabel("widget.appshell.topbar.controls") val controls: WindowControlsMode = WindowControlsMode.Auto,
)

/**
 * Top region: the custom title bar. Replaces the OS chrome and hosts the
 * breadcrumb / status widgets (the appshell.topbar sub-surface), a draggable
 * center lane, and the caption buttons, placed left on macOS, right elsewhere, and shown per
 * [WindowControlsMode] (hidden by default where the window allows none of its
 * actions, see [dev.hivens.window.api.WindowState.allows], and in full screen). removable=false, because
 * losing the bar would strand window controls on a floating DE.
 */
@Widget(
    id = "appshell.region.top",
    enter = "none",
    displayName = "widget.appshell.region.top",
    removable = false,
    propsClass = ShellTopRegionProps::class,
    slots = ["left", "center", "right"],
)
@Composable
fun ShellTopRegion(instance: WidgetInstance) {
    val props = instance.rememberProps<ShellTopRegionProps>()
    // With no window above, a preview say, it is taken to draw its own frame and allow everything.
    val window = rememberScopedSource(HostSystemKeys.Window).valueOrNull()
    val now = window.standing()
    // A window that does not wear its own frame has the system's caption buttons and drag, or none from anybody, so
    // the bar's stand down. The breadcrumb still renders: it is content, not window chrome.
    val ownFrame = now == null || now.chrome == WindowChrome.Own
    val allows = now?.allows ?: WindowAllows()
    // A window without a frame has no buttons of anybody's to draw: a phone's, or a preview's.
    val showControls = now != null && now.chrome != WindowChrome.Absent && props.controls.resolved(allows, ownFrame, now.visibility == WindowVisibility.Fullscreen)
    // In edit mode the center is a widget drop-lane, not a window-drag zone.
    // Otherwise dragging there moves the window instead of rearranging widgets.
    val editing = LocalArranging.current

    val round = NxShapes.card
    val square = CornerSize(0.dp)
    // Hug = flush to the window's top edge, only the bottom corners curve into the
    // body so it reads as part of the chrome; Float = a detached, inset, all-round
    // pill; Rect = a plain flush rectangle.
    val shape = when (props.cornerStyle) {
        CornerStyle.Hug   -> round.copy(topStart = square, topEnd = square)
        CornerStyle.Float -> round
        CornerStyle.Rect  -> RectangleShape
    }
    val opacity = props.opacityPct.takeIf { it >= 0 }?.let { it / 100f }
    val outerPad = if (props.cornerStyle == CornerStyle.Float) 6.dp else 0.dp

    @Composable
    fun Caption() {
        if (showControls && window != null) WindowControls(window, now)
    }

    // Where the right rail lies over the content instead of beside it, this brings it up through the rail's own command.
    val toggleRail = rememberScopedAction(RailsKeys.ToggleRight)
    val railOverlay = rememberScopedSource(RailsKeys.Right).valueOrNull()?.over == true

    @Composable
    fun RailToggle() {
        if (railOverlay && toggleRail != null) {
            NxIconButton(
                icon = NxIcon.ViewSidebar,
                contentDescription = null,
                onClick = toggleRail,
                tooltip = false,
            )
        }
    }

    @Composable
    fun RowScope.DragLane() {
        Box(
            Modifier.weight(1f).fillMaxHeight()
                .then(if (editing || !ownFrame) Modifier else dragLane(window, "${instance.instanceId}.drag", allows.maximizable)),
            contentAlignment = Alignment.Center,
        ) {
            Box(if (ownFrame) frameRegion(window, "${instance.instanceId}.center", FrameRole.Keeps) else Modifier) {
                SlotRenderer(instance, SlotId("center"), spacing = 4.dp)
            }
        }
    }

    // Padding BEFORE height, so Float's inset is a margin around the bar rather
    // than a bite out of it. After the height it was applied inside: a 44dp bar
    // asked for under Float drew 32, and the minimum 36 drew 24, with the height
    // control silently meaning two different things depending on the corner one.
    val edge = rememberWindowEdges()
    // Float is a pill held off every edge already, so the bar itself only grows under the status
    // bar for the shapes that run flush to the top.
    val flush = props.cornerStyle != CornerStyle.Float
    val topEdge = if (flush) edge.top else 0.dp
    val barModifier = Modifier.fillMaxWidth().padding(outerPad).height(props.heightDp.dp + topEdge)

    when (props.groupStyle) {
        GroupStyle.LineSeparated -> NxSurface(
            SurfaceKind.Chrome, barModifier, shape,
            opacity = opacity, blurDp = props.blurDp.toFloat(),
        ) {
            // The caption buttons run to the window's edge, so the close button sits
            // in the corner, where a maximised window's close is hit by throwing the
            // pointer there. The gutter stays on the side that has none.
            val captionEnd = showControls && !ON_MAC
            val captionStart = showControls && ON_MAC
            Row(
                Modifier.fillMaxSize().padding(
                    top = topEdge,
                    start = (if (captionStart) 0.dp else 6.dp) + edge.start,
                    end = (if (captionEnd) 0.dp else 6.dp) + edge.end,
                ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (ON_MAC) Caption()
                AppGlyph()
                BarDivider()
                SlotRenderer(instance, SlotId("left"), spacing = 4.dp)
                DragLane()
                SlotRenderer(instance, SlotId("right"), spacing = 4.dp)
                RailToggle()
                if (!ON_MAC) Caption()
            }
        }

        GroupStyle.Pills -> Row(
            // The gutter exists to keep the pills off the window edge. Float already
            // holds them off it, and applying both put the row 12dp in horizontally
            // against 6dp vertically.
            barModifier.padding(
                top = topEdge,
                start = (if (props.cornerStyle == CornerStyle.Float) 0.dp else 6.dp) + edge.start,
                end = (if (props.cornerStyle == CornerStyle.Float) 0.dp else 6.dp) + edge.end,
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (ON_MAC && showControls) {
                NxSurface(SurfaceKind.Chrome, Modifier.fillMaxHeight(), shape, opacity = opacity, blurDp = props.blurDp.toFloat()) { Caption() }
            }
            AppGlyph()
            NxSurface(
                SurfaceKind.Chrome, Modifier.fillMaxHeight(), shape,
                opacity = opacity, blurDp = props.blurDp.toFloat(),
            ) {
                Row(Modifier.fillMaxHeight().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    SlotRenderer(instance, SlotId("left"), spacing = 4.dp)
                }
            }
            DragLane()
            NxSurface(
                SurfaceKind.Chrome, Modifier.fillMaxHeight(), shape,
                opacity = opacity, blurDp = props.blurDp.toFloat(),
            ) {
                Row(Modifier.fillMaxHeight().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    SlotRenderer(instance, SlotId("right"), spacing = 4.dp)
                }
            }
            RailToggle()
            if (!ON_MAC && showControls) {
                NxSurface(SurfaceKind.Chrome, Modifier.fillMaxHeight(), shape, opacity = opacity, blurDp = props.blurDp.toFloat()) { Caption() }
            }
        }
    }
}

/** The application's mark at the bar's left edge, in the lead colour, or a crescent moon for an application that has none. No slot, so it stands there in every layout. */
@Composable
private fun AppGlyph() {
    val mark = remember { runCatching { AppInformation.found.mark }.getOrNull() }
    if (mark == null) {
        Symbol(NxIcon.DarkMode, contentDescription = null, modifier = Modifier.padding(start = 10.dp, end = 6.dp), tint = NxColor.lead(), size = 20.dp)
    } else {
        Image(
            rememberMarkPainter(mark, heavier = MARK_HEAVIER),
            contentDescription = null,
            modifier = Modifier.padding(start = 8.dp, end = 4.dp).size(24.dp),
            colorFilter = ColorFilter.tint(NxColor.lead()),
        )
    }
}

/** What brings the lines of a mark drawn this small up to those of the glyphs beside it. */
private const val MARK_HEAVIER = 18f

/** Hairline separating the app glyph (identity) from the navigation + breadcrumb
 *  cluster, so the two read as distinct zones rather than one crowded row. */
@Composable
private fun BarDivider() {
    NxVerticalDivider(
        modifier = Modifier.height(18.dp).padding(horizontal = 4.dp),
        color = NxInk.line,
    )
}
