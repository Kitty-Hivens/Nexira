package dev.hivens.rails

import androidx.compose.ui.geometry.Size
import dev.hivens.widget.api.CompositionKeys
import dev.hivens.ui.theme.NxShapes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import dev.hivens.ui.surface.NxSurface
import dev.hivens.widget.api.ContentPane
import dev.hivens.widget.api.reportsContentPane
import dev.hivens.widget.api.LocalDocument
import dev.hivens.widget.api.LocalSlotPath
import dev.hivens.scope.PublishSource
import dev.hivens.widget.api.SlotRenderer
import dev.hivens.widget.api.rememberProps
import dev.hivens.widget.model.PropLabel
import dev.hivens.widget.model.PropRange
import dev.hivens.widget.model.SlotId
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.widgets
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.surface.defaultOpacity
import kotlinx.serialization.json.intOrNull
import dev.hivens.ui.nx.rememberWindowEdges
import androidx.compose.foundation.layout.Column

/**
 * Props for the CENTRE region: the page under every screen.
 *
 * It had five, of which it read one. The other four (a width the weight decides, a
 * divider the rails draw, a collapse it does not have and the swipe that would drive
 * it) were a props class shared with regions that do use them, so the panel offered
 * the centre four knobs that moved nothing.
 *
 * The one it did read was a raw alpha handed to the tinting helper, which snaps to a
 * tonal rung on light: two different numbers came out as one pixel there, and no
 * amount of the slider made the page translucent. It is an [NxSurface] like its
 * siblings now, so the same pair of values means the same thing in all four regions.
 */
@Serializable
data class ShellCenterRegionProps(
    @PropLabel("widget.appshell.region.opacityPct") @PropRange(-1.0, 100.0) val opacityPct: Int = 0,
    @PropLabel("widget.appshell.region.blurDp") @PropRange(0.0, 40.0) val blurDp: Int = 0,
)

/**
 * A region's plane, as the two numbers it actually has.
 *
 * They were one name before, a preset, and the name moved both at once, in
 * opposite directions: one step was blur 18 at 55% fill, the next blur 28 at 45%, so
 * asking for more blur quietly asked for less fill. Two of the four values the preset
 * carried never reached a pixel at all.
 *
 * -1 means "the kind's own", which is solid.
 */
internal fun Int.regionOpacity(): Float? = takeIf { it >= 0 }?.let { it / 100f }

/**
 * Center region: the content pane, whose body holds the pages host in the standard
 * document. Carries weight=1 in the default layout so it flexes between the two
 * rails. removable=false and never collapsible: without it there is no content area.
 */
@Widget(
    id = "appshell.region.center",
    enter = "none",
    displayName = "widget.appshell.region.center",
    removable = false,
    propsClass = ShellCenterRegionProps::class,
    slots = ["layers", "body", "bottom"],
)
@Composable
fun ShellCenterRegion(instance: WidgetInstance) {
    val props = instance.rememberProps<ShellCenterRegionProps>()
    // The wedge is the chrome reaching around the corner, so it takes the rail's own
    // colour rather than one of its own: the step above the page, at the opacity the
    // rail actually draws at. It only does its job while it is exactly that colour, so
    // the rail's named opacity is read off the document rather than assumed.
    val document = LocalDocument.current
    val composition = LocalSlotPath.current.composition
    val railOpacity = remember(document, composition) {
        // Read as the region's own props class reads it: a value of the wrong shape
        // in a hand-edited file is no opacity rather than a throw in the region that
        // is always on screen, which restarted the shell on every start.
        (document?.compositions?.get(composition)?.widgets()?.firstOrNull { it.kind.value == "appshell.region.left" }
            ?.props?.get("opacityPct") as? JsonPrimitive)?.intOrNull?.regionOpacity()
    }
    val chrome = NxColor.depth(1).copy(alpha = railOpacity ?: SurfaceKind.Chrome.defaultOpacity())
    val cornerDp = with(LocalDensity.current) { NxShapes.card.topStart.toPx(Size.Zero, this).toDp() }
    // This rectangle is what the editor's overlays sit over, published for whatever
    // in the composition reads it. Reported rather than reconstructed from the rails'
    // props: a rail animates, folds itself away on a narrow window and carries an
    // inset, so the props do not carry the answer.
    val pane = remember { ContentPane() }
    PublishSource(CompositionKeys.ContentPane, pane)
    // onGloballyPositioned never fires for a node that is removed, so without this
    // the holder keeps the last rectangle for good and the overlays stay inset
    // around a pane that is no longer on screen.
    DisposableEffect(pane) {
        onDispose { pane.bounds = null }
    }
    NxSurface(
        SurfaceKind.Chrome,
        Modifier.fillMaxSize().reportsContentPane(pane),
        RectangleShape,
        opacity = props.opacityPct.regionOpacity(), blurDp = props.blurDp.toFloat(),
    ) {
        // Under everything the screen draws: a layer for decor, a field of
        // particles say, that shows wherever the screen leaves the pane open.
        SlotRenderer(instance, SlotId("layers"), Modifier.matchParentSize())
        val edge = rememberWindowEdges()
        Box(Modifier.fillMaxSize().padding(end = edge.end, bottom = edge.bottom)) {
        // The page shown, through the pages host the standard document puts here.
        SlotRenderer(instance, SlotId("body"), Modifier.fillMaxSize())
        // Nestle the content's top-start corner into the chrome (Modrinth-style).
        // A chrome-colored wedge, not a clip: clipping the (transparent over a
        // wallpaper) content would be invisible, the wedge reads either way.
        Box(
            Modifier.size(cornerDp).align(Alignment.TopStart).drawBehind {
                val r = size.minDimension
                val square = Path().apply { addRect(Rect(0f, 0f, r, r)) }
                val disc = Path().apply { addOval(Rect(0f, 0f, 2 * r, 2 * r)) }
                val wedge = Path().apply { op(square, disc, PathOperation.Difference) }
                drawPath(wedge, chrome)
            },
        )
        // Floating overlay lane. Inside the centre rather than at the window
        // root so anything docked here is bounded by the content column and
        // never rides over the rails, and above centerBody so it is not
        // scrolled away by whatever screen is mounted. It reserves no space:
        // an empty slot measures to nothing and an occupied one draws on top.
        SlotRenderer(instance, SlotId("bottom"), Modifier.fillMaxSize())
        }
    }
}

/**
 * Body region: the nested Row of the three original shell regions (left rail,
 * center, right panel). It exists so the root surface can stack the top bar over
 * the body in a Column; the Row itself lives in the appshell.body sub-surface
 * (the arrangement comes from that slot, mirroring the appshell.leftrail nesting).
 * removable=false, since it carries the entire app body.
 */
@Widget(id = "appshell.region.body", enter = "none", displayName = "widget.appshell.region.body", removable = false, slots = ["content"])
@Composable
fun ShellBodyRegion(instance: WidgetInstance) {
    SlotRenderer(instance, SlotId("content"), Modifier.fillMaxSize())
}
