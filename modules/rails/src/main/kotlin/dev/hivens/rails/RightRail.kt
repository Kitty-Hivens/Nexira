package dev.hivens.rails

import androidx.compose.runtime.collectAsState
import dev.hivens.window.api.WindowChrome
import dev.hivens.system.api.HostSystemKeys
import dev.hivens.ui.theme.NxShapes
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import dev.hivens.ui.layers.DismissOnBack
import dev.hivens.ui.surface.NxSurface
import dev.hivens.widget.api.LocalArranging
import dev.hivens.scope.PublishCommand
import dev.hivens.scope.PublishSource
import dev.hivens.widget.api.rememberWidgetState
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
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.rails.api.RailsKeys
import dev.hivens.rails.api.RightRail
import dev.hivens.ui.nx.rememberWindowEdges
import androidx.compose.foundation.layout.Column

/**
 * Props for the RIGHT region. It draws no divider, so no divider knob exists here:
 * the prop panel shows only what works. Defaults are the panel's shipped look: the
 * panel's own solid body, no blur, swipe-to-collapse off.
 */
@Serializable
data class ShellRightRegionProps(
    @PropLabel("widget.appshell.region.widthDp") @PropRange(0.0, 600.0) val widthDp: Int = 0,
    @PropLabel("widget.appshell.region.collapsed") val collapsed: Boolean = false,
    @PropLabel("widget.appshell.region.swipeToCollapse") val swipeToCollapse: Boolean = false,
    @PropLabel("widget.appshell.region.opacityPct") @PropRange(-1.0, 100.0) val opacityPct: Int = -1,
    @PropLabel("widget.appshell.region.blurDp") @PropRange(0.0, 40.0) val blurDp: Int = 0,
)

private const val RAIL_COLLAPSED_GRAB = 0 // collapsed reserves no width and is not part of the layout, reopen via Ctrl+N
internal val AUTO_COLLAPSE_BELOW = 980.dp   // window narrower than this auto-collapses the right rail

/**
 * The right rail's width when nothing overrides it.
 *
 * Mirrors what the bundled layout stores, the way [NAV_RAIL_DEFAULT_WIDTH] does,
 * so a graph that lost the prop draws the rail it always drew. The editor used to
 * read this to inset its own chrome; it measures the content pane now, so this is
 * the rail's business alone.
 */
internal val RAIL_DEFAULT_WIDTH = 265.dp

/**
 * How far the panel sits off the window's edges: clear of the top bar, the bottom
 * and the content, flush to the right where the window ends.
 *
 * The inset and the rounding used to be a second plane the kernel drew around the
 * region, so the panel was a rounded card containing a square full-bleed one. One
 * plane draws both now. The radius is the style's panel corner rather than a number,
 * which is what it always was: the old record stored 14, the value that token has
 * under Celestia, and a flat form had no way to square it.
 */
private val RAIL_INSET = 4.dp

/**
 * Right region: the divider plus the news panel. removable=false. No handles or
 * strips: a horizontal swipe anywhere on the rail shuts it (the width tracks the
 * pointer and snaps on release; vertical scrolls and taps still reach the news).
 *
 * Collapsed it reserves no width at all (see [RAIL_COLLAPSED_GRAB]) in either mode,
 * so there is nothing left on screen to swipe, and it reopens through Ctrl+N. Edit
 * mode used to draw a 22dp strip so the region stayed hoverable for a mouse Tune,
 * but that strip narrowed the editing canvas below its live width, so it is gone and
 * Ctrl+N is the reopen. Ctrl+N does not reach it while the window is under
 * [AUTO_COLLAPSE_BELOW]: the auto-collapse is not a state the chord can leave,
 * because there is no room to open into. This used to describe a slim catch at the edge; the catch
 * went to zero and the sentence outlived it. Edit mode keeps the static
 * prop-driven behaviour.
 */
@Widget(
    id = "appshell.region.right",
    enter = "none",
    displayName = "widget.appshell.region.right",
    removable = false,
    propsClass = ShellRightRegionProps::class,
    slots = ["main", "bottom"],
)
@Composable
fun ShellRightRegion(instance: WidgetInstance) {
    val props = instance.rememberProps<ShellRightRegionProps>()
    // The panel is a [SurfaceKind.Panel]: one step above the page plus a
    // luminance-derived bevel, so it reads as a distinct plane over any wallpaper
    // and with none. Its opacity and blur are
    // the editable pair.
    val editing = LocalArranging.current
    // Whether the rail is folded is the rail's own state, kept for it between runs, and
    // not its arrangement: folding it is no edit of the interface. Until it is folded or
    // opened the arrangement's word stands.
    var fold by instance.rememberWidgetState { RailFold() }
    val folded = fold.collapsed ?: props.collapsed
    val currentlyFolded by rememberUpdatedState(folded)
    val toggleCollapse: () -> Unit = { fold = RailFold(!currentlyFolded) }
    // Where a swipe left the rail, written as that value rather than as a flip. The
    // gesture outlives recomposition, and a flip decided against the state it was
    // created with skipped the write after Ctrl+N had changed it: the rail shut on
    // screen and stayed open in the file, so the next Ctrl+N did nothing visible.
    val setCollapsed: (Boolean) -> Unit = { collapse -> fold = RailFold(collapse) }
    val currentSetCollapsed by rememberUpdatedState(setCollapsed)
    val currentlyCollapsed by rememberUpdatedState(folded)
    val density = LocalDensity.current
    // Auto-collapse on a narrow window so the rail stops reserving ~265dp the
    // content can't use: the widgets reclaim the width and the pack banner
    // reaches the edge. A manual collapse still applies, and swipe-to-open is
    // suppressed while auto-collapsed (no room to open into).
    val windowWidthDp = with(density) { LocalWindowInfo.current.containerSize.width.toDp() }
    val autoCollapsed = windowWidthDp < AUTO_COLLAPSE_BELOW
    // A phone has no chord to bring a folded rail back with, so there it opens over the content.
    val onPhone = rememberScopedSource(HostSystemKeys.Window).valueOrNull()?.state?.collectAsState()?.value?.chrome == WindowChrome.Absent
    val overlayHost = autoCollapsed && onPhone
    var overlayOpen by remember { mutableStateOf(false) }
    // Asked of the rail by whatever in the composition asks, the input widget or the top bar's toggle. Over the content
    // it opens and shuts the overlay and leaves the saved state alone: the stored fold is the wide window's.
    PublishCommand(RailsKeys.ToggleRight) { if (overlayHost) overlayOpen = !overlayOpen else toggleCollapse() }

    PublishSource(RailsKeys.Right, RightRail(open = if (overlayHost) overlayOpen else !folded && !autoCollapsed, over = overlayHost))

    // The panel as a movableContentOf so the editing <-> non-editing branch swap below
    // (driven by the static LocalArranging) MOVES the panel, and its news SlotRenderer's
    // loaded state, instead of disposing and reloading it on every Ctrl+E.
    val rightPanelMovable = remember {
        movableContentOf { RightPanel(instance) }
    }

    val panelShape = NxShapes.sheet

    // Edit mode: static, no swipe/animation.
    if (editing) {
        // Collapsed reserves nothing in edit mode too, so the editing canvas is the
        // width it will be live: no 22dp strip stealing from the centre and pushing
        // right-edge widgets into an overflow that exists only while editing. Reopen
        // stays Ctrl+N (window-scoped, fires while editing), so nothing is stranded.
        if (folded) return
        val sized = Modifier.width(if (props.widthDp > 0) props.widthDp.dp else RAIL_DEFAULT_WIDTH)
        NxSurface(
            SurfaceKind.Panel,
            sized.fillMaxHeight().padding(start = RAIL_INSET, top = RAIL_INSET, bottom = RAIL_INSET).clip(panelShape),
            panelShape,
            opacity = props.opacityPct.regionOpacity(), blurDp = props.blurDp.toFloat(),
        ) {
            rightPanelMovable()
        }
        return
    }

    // Folded away by the width of the window on a host that opens it over the content (see
    // RightRailOverlay): no width in the row, and the toggle signal shows and hides it.
    if (overlayHost) {
        val edge = rememberWindowEdges()
        DismissOnBack(enabled = overlayOpen) { overlayOpen = false }
        RightRailOverlay(
            open = overlayOpen,
            onOpen = { overlayOpen = true },
            onClose = { overlayOpen = false },
            panelWidth = if (props.widthDp > 0) props.widthDp.dp else RAIL_DEFAULT_WIDTH,
            opacity = props.opacityPct.regionOpacity(),
            blurDp = props.blurDp.toFloat(),
            bottomInset = edge.bottom,
            endInset = edge.end,
        ) { rightPanelMovable() }
        return
    }
    val effectiveCollapsed = folded || autoCollapsed
    val expandedWidth = if (props.widthDp > 0) props.widthDp.dp else RAIL_DEFAULT_WIDTH
    val expandedPx  = with(density) { expandedWidth.toPx() }
    // Collapsed reserves nothing, so there is no catch to drag: RAIL_COLLAPSED_GRAB
    // is zero and the drag below only ever ranges from there to the full width.
    val collapsedPx = with(density) { RAIL_COLLAPSED_GRAB.dp.toPx() }
    val widthAnim = remember { Animatable(if (effectiveCollapsed) collapsedPx else expandedPx) }
    val scope = rememberCoroutineScope()

    // Snap to the target whenever it changes from outside a drag (Ctrl+N / width
    // edit / window crossing the auto-collapse width). A drag never changes these
    // keys mid-flight, so it is not interrupted.
    LaunchedEffect(effectiveCollapsed, expandedPx, collapsedPx) {
        widthAnim.animateTo(if (effectiveCollapsed) collapsedPx else expandedPx)
    }

    // Horizontal swipe anywhere on the rail opens / closes it; vertical scrolls
    // and taps still reach the news (orthogonal gestures arbitrate by direction),
    // so it never fights the widgets. No handle, no strip, no fade.
    val swipe = if (props.swipeToCollapse && !autoCollapsed) {
        Modifier.pointerInput(collapsedPx, expandedPx) {
            detectRailSwipe(
                onDrag = { delta ->
                    scope.launch { widthAnim.snapTo((widthAnim.value - delta).coerceIn(collapsedPx, expandedPx)) }
                },
                onEnd = {
                    val collapse = widthAnim.value < (collapsedPx + expandedPx) / 2f
                    scope.launch { widthAnim.animateTo(if (collapse) collapsedPx else expandedPx) }
                    currentSetCollapsed(collapse)
                },
                // A swipe cut short goes back where the rail stands rather than
                // staying at whatever partial width the pointer left it.
                onCancel = {
                    scope.launch { widthAnim.animateTo(if (currentlyCollapsed) collapsedPx else expandedPx) }
                },
            )
        }
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .width(with(density) { widthAnim.value.toDp() })
            .fillMaxHeight()
            .clipToBounds()
            .then(swipe),
    ) {
        // Hide the content while basically collapsed so the slim catch shows no
        // clipped sliver. It wipes in (at full width, requiredWidth, no reflow)
        // as the rail widens.
        if (widthAnim.value > collapsedPx + 1f) {
            NxSurface(
                SurfaceKind.Panel,
                Modifier.fillMaxSize().padding(start = RAIL_INSET, top = RAIL_INSET, bottom = RAIL_INSET).clip(panelShape),
                panelShape,
                opacity = props.opacityPct.regionOpacity(), blurDp = props.blurDp.toFloat(),
            ) {
                Row(modifier = Modifier.requiredWidth(expandedWidth).fillMaxHeight()) {
                    Box(Modifier.weight(1f).fillMaxHeight()) { rightPanelMovable() }
                }
            }
        }
    }
}

/**
 * A sideways drag over a whole rail, told apart from a press on what stands on it by a finger's distance for a mouse as
 * well. Compose takes a mouse for dragging after a fraction of a dp, so a click that moved by a pixel went to the rail and
 * not to the card under it.
 */
internal suspend fun PointerInputScope.detectRailSwipe(onDrag: (Float) -> Unit, onEnd: () -> Unit, onCancel: () -> Unit) = awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false)
    var past = 0f
    val begun = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
        change.consume()
        past = over
    } ?: return@awaitEachGesture
    onDrag(past)
    val released = horizontalDrag(begun.id) { change ->
        onDrag(change.positionChange().x)
        change.consume()
    }
    if (released) onEnd() else onCancel()
}

/**
 * The right rail's own state: whether it is folded, null until it is folded or opened, when the
 * arrangement's [ShellRightRegionProps.collapsed] stands.
 */
@Serializable
internal data class RailFold(val collapsed: Boolean? = null)

/** What the panel holds: a slot that takes the height, and one pinned under it. */
@Composable
private fun RightPanel(instance: WidgetInstance) {
    Column(Modifier.fillMaxSize()) {
        SlotRenderer(instance, SlotId("main"), Modifier.weight(1f).fillMaxWidth())
        SlotRenderer(instance, SlotId("bottom"), Modifier.fillMaxWidth())
    }
}
