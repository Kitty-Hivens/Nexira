package dev.hivens.ui.widgets.shell

import dev.hivens.widget.api.CompositionKeys
import dev.hivens.ui.nx.NxVerticalDivider
import dev.hivens.ui.theme.NxShapes
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.union
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.SessionState
import dev.hivens.ui.AppSidebar
import dev.hivens.ui.RightPanel
import dev.hivens.ui.chrome.HOST_IS_MAC
import dev.hivens.ui.navigation.LauncherScreens
import dev.hivens.ui.nx.NxIconButton
import dev.hivens.ui.chrome.LocalRightRailSheet
import dev.hivens.ui.chrome.LocalWindowFrame
import dev.hivens.ui.chrome.WindowControlsMode
import dev.hivens.ui.chrome.resolved
import dev.hivens.ui.components.rememberSignOutRequest
import dev.hivens.ui.customization.LocalCustomization
import dev.hivens.ui.customization.NavSelectionStyle
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.layers.DismissOnBack
import dev.hivens.ui.surface.NxSurface
import dev.hivens.widget.api.ContentPane
import dev.hivens.widget.api.reportsContentPane
import dev.hivens.widget.api.LocalArranging
import dev.hivens.widget.api.LocalDocument
import dev.hivens.widget.api.LocalSlotPath
import dev.hivens.widget.api.PublishCommand
import dev.hivens.widget.api.PublishSource
import dev.hivens.widget.api.WindowCapabilities
import dev.hivens.widget.api.WindowKeys
import dev.hivens.widget.api.rememberWidgetState
import dev.hivens.widget.api.SlotRenderer
import dev.hivens.widget.api.rememberProps
import dev.hivens.widget.api.rememberScopedCommand
import dev.hivens.widget.api.rememberScopedSource
import dev.hivens.widget.api.valueOrNull
import dev.hivens.widget.model.PropColor
import dev.hivens.widget.model.PropLabel
import dev.hivens.widget.model.PropRange
import dev.hivens.widget.model.SlotId
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.widgets
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.surface.defaultOpacity
import kotlinx.serialization.json.intOrNull
import dev.hivens.pages.api.PagesKeys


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

/**
 * Props for the LEFT region (the navigation rail). Like the right panel it renders its
 * own [NxSurface], as chrome: solid in the step above the page by default, glass when
 * the layout names an opacity under one.
 *
 * The last four say how the rail marks its active entry, which it hands the entries in
 * its slots ([LocalNavSelection]). Where the rail's record has none of its own, a choice
 * a build before them kept in the customization file stands in ([railProps]).
 */
@Serializable
data class ShellLeftRegionProps(
    @PropLabel("widget.appshell.region.widthDp") @PropRange(0.0, 600.0) val widthDp: Int = 0,
    @PropLabel("widget.appshell.region.showDivider") val showDivider: Boolean = false,
    @PropLabel("widget.appshell.region.collapsed") val collapsed: Boolean = false,
    @PropLabel("widget.appshell.region.opacityPct") @PropRange(-1.0, 100.0) val opacityPct: Int = -1,
    @PropLabel("widget.appshell.region.blurDp") @PropRange(0.0, 40.0) val blurDp: Int = 0,
    @PropLabel("widget.appshell.region.navSelectionStyle") val navSelectionStyle: NavSelectionStyle = NavSelectionStyle.Pill,
    @PropLabel("widget.appshell.region.navSelectionAccent") @PropColor val navSelectionAccent: String = "",
    @PropLabel("widget.appshell.region.navSelectionOutlineIcons") val navSelectionOutlineIcons: Boolean = false,
    @PropLabel("widget.appshell.region.navHoverHighlight") val navHoverHighlight: Boolean = true,
)

/**
 * What the system keeps for itself at each edge: the bars, a cutout, the keyboard. The regions
 * draw their backgrounds under it and pad their content by it, so the window reads as filling the
 * screen. All zero on a desktop window, where nothing is left for the system to claim.
 */
private class EdgeInsets(val top: Dp, val bottom: Dp, val start: Dp, val end: Dp)

@Composable
private fun rememberEdgeInsets(): EdgeInsets {
    val direction = LocalLayoutDirection.current
    // The bars and the keyboard, not the cutout: a phone held sideways reports its camera as a band the
    // height of the screen, and keeping content out of all of it left a margin on one side alone.
    val padding = WindowInsets.systemBars.union(WindowInsets.ime).asPaddingValues()
    return EdgeInsets(
        top = padding.calculateTopPadding(),
        bottom = padding.calculateBottomPadding(),
        start = padding.calculateStartPadding(direction),
        end = padding.calculateEndPadding(direction),
    )
}

@Composable
private fun RowScope.RegionDivider(show: Boolean) {
    if (show) NxVerticalDivider(Modifier.fillMaxHeight(), color = NxInk.line)
}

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
    drawsOwnSurface = true,
    needs = ["nav.show"],
)
@Composable
fun ShellLeftRegion(instance: WidgetInstance) {
    val props = instance.withCarriedLook(LocalCustomization.current).rememberProps<ShellLeftRegionProps>()
    if (props.collapsed) {
        if (LocalArranging.current) CollapsedRegionStrip()
        return
    }
    val appState = rememberScopedSource(AccountKeys.Session).valueOrNull()
    val show = rememberScopedCommand(PagesKeys.Show) ?: return
    val start = rememberScopedSource(PagesKeys.Start).valueOrNull()
    // Asks first, through the window's sign-out question.
    val signOut = rememberSignOutRequest()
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
        val edge = rememberEdgeInsets()
        val railWidth = Modifier.width((if (props.widthDp > 0) props.widthDp.dp else NAV_RAIL_DEFAULT_WIDTH) + edge.start)
        // The rail is chrome, solid unless the layout says otherwise. AppSidebar's
        // NavigationRail is transparent so this owns the background, and the divider
        // stays OUTSIDE the surface so the body covers exactly the rail.
        NxSurface(
            SurfaceKind.Chrome, railWidth.fillMaxHeight(), RectangleShape,
            opacity = props.opacityPct.regionOpacity(), blurDp = props.blurDp.toFloat(),
        ) {
            CompositionLocalProvider(LocalNavSelection provides props.navSelection()) {
                AppSidebar(
                    instance        = instance,
                    isAuthenticated = appState is SessionState.SignedIn && signOut != null,
                    onSection       = { show(LauncherScreens.section(it, start)) },
                    onLogout        = signOut ?: {},
                    modifier        = Modifier.fillMaxSize().padding(start = edge.start, bottom = edge.bottom),
                )
            }
        }
        RegionDivider(props.showDivider)
    }
}

/**
 * The nav rail's width when nothing overrides it.
 *
 * Mirrors what the bundled layout stores, so a graph that lost the prop draws the
 * rail it always drew rather than a rail of some other size.
 */
val NAV_RAIL_DEFAULT_WIDTH = 65.dp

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
    drawsOwnSurface = true,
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
    val cornerDp = 12.dp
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
        val edge = rememberEdgeInsets()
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
    drawsOwnSurface = true,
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
    val overlayHost = autoCollapsed && LocalRightRailSheet.current
    var overlayOpen by remember { mutableStateOf(false) }
    // Asked of the rail by whatever in the composition asks, the input widget or the top bar's toggle. Over the content
    // it opens and shuts the overlay and leaves the saved state alone: the stored fold is the wide window's.
    PublishCommand(ShellKeys.ToggleRightRail) { if (overlayHost) overlayOpen = !overlayOpen else toggleCollapse() }

    // RightPanel as a movableContentOf so the editing <-> non-editing branch swap below
    // (driven by the static LocalArranging) MOVES the panel, and its news SlotRenderer's
    // loaded state, instead of disposing and reloading it on every Ctrl+E.
    val rightPanelMovable = remember {
        movableContentOf { RightPanel(instance, Modifier.fillMaxSize()) }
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
        val edge = rememberEdgeInsets()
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
            detectHorizontalDragGestures(
                onHorizontalDrag = { change, delta ->
                    change.consume()
                    scope.launch { widthAnim.snapTo((widthAnim.value - delta).coerceIn(collapsedPx, expandedPx)) }
                },
                onDragEnd = {
                    val collapse = widthAnim.value < (collapsedPx + expandedPx) / 2f
                    scope.launch { widthAnim.animateTo(if (collapse) collapsedPx else expandedPx) }
                    currentSetCollapsed(collapse)
                },
                // A swipe cut short goes back where the rail stands rather than
                // staying at whatever partial width the pointer left it.
                onDragCancel = {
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

// ── Top region: the custom title bar ──────────────────────────────────────────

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
 * center lane, and the caption buttons. Caption buttons are chrome (not a
 * widget): placed left on macOS, right elsewhere, and shown per
 * [WindowControlsMode] (hidden by default where the window allows none of its
 * actions, see [dev.hivens.widget.api.WindowState.allowed]). removable=false, because
 * losing the bar would strand window controls on a floating DE.
 */
@Widget(
    id = "appshell.region.top",
    enter = "none",
    displayName = "widget.appshell.region.top",
    removable = false,
    propsClass = ShellTopRegionProps::class,
    drawsOwnSurface = true,
    slots = ["left", "center", "right"],
)
@Composable
fun ShellTopRegion(instance: WidgetInstance) {
    val props = instance.rememberProps<ShellTopRegionProps>()
    val frame = LocalWindowFrame.current
    // The window as its level publishes it. With no window level above, a preview say, it is taken to wear its own
    // frame and allow everything.
    val window = rememberScopedSource(WindowKeys.State).valueOrNull()
    // A window that does not wear its own frame has the system's caption buttons and drag, or none from anybody, so
    // the bar's stand down. The breadcrumb still renders: it is content, not window chrome.
    val ownFrame = window?.ownFrame ?: true
    val allowed = window?.allowed ?: WindowCapabilities.Everything
    val showControls = props.controls.resolved(allowed, ownFrame) && frame != null
    // In edit mode the center is a widget drop-lane, not a window-drag zone.
    // Otherwise dragging there moves the window instead of rearranging widgets.
    val editing = LocalArranging.current

    val corner = 12.dp
    // Hug = flush to the window's top edge, only the bottom corners curve into the
    // body so it reads as part of the chrome; Float = a detached, inset, all-round
    // pill; Rect = a plain flush rectangle.
    val shape = when (props.cornerStyle) {
        CornerStyle.Hug   -> RoundedCornerShape(bottomStart = corner, bottomEnd = corner)
        CornerStyle.Float -> RoundedCornerShape(corner)
        CornerStyle.Rect  -> RectangleShape
    }
    val outerPad = if (props.cornerStyle == CornerStyle.Float) 6.dp else 0.dp

    @Composable
    fun Caption() {
        if (showControls) frame.Controls()
    }

    // Fixed chrome, like the glyph: where the right rail lies over the content instead of beside
    // it, this brings it up through the rail's own command.
    val toggleRail = rememberScopedCommand(ShellKeys.ToggleRightRail)
    val railWidthDp = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    val railOverlay = LocalRightRailSheet.current && railWidthDp < AUTO_COLLAPSE_BELOW

    @Composable
    fun RailToggle() {
        if (railOverlay && toggleRail != null) {
            NxIconButton(
                icon = NxIcon.ViewSidebar,
                contentDescription = null,
                onClick = { toggleRail(Unit) },
                tooltip = false,
            )
        }
    }

    @Composable
    fun RowScope.DragLane() {
        Box(
            Modifier.weight(1f).fillMaxHeight()
                .then(if (editing || !ownFrame || frame == null) Modifier else with(frame) { Modifier.dragArea() }),
            contentAlignment = Alignment.Center,
        ) {
            Box(if (frame == null) Modifier else with(frame) { Modifier.dragExclusion() }) {
                SlotRenderer(instance, SlotId("center"), spacing = 4.dp)
            }
        }
    }

    // Padding BEFORE height, so Float's inset is a margin around the bar rather
    // than a bite out of it. After the height it was applied inside: a 44dp bar
    // asked for under Float drew 32, and the minimum 36 drew 24, with the height
    // control silently meaning two different things depending on the corner one.
    val edge = rememberEdgeInsets()
    // Float is a pill held off every edge already, so the bar itself only grows under the status
    // bar for the shapes that run flush to the top.
    val flush = props.cornerStyle != CornerStyle.Float
    val topEdge = if (flush) edge.top else 0.dp
    val barModifier = Modifier.fillMaxWidth().padding(outerPad).height(props.heightDp.dp + topEdge)

    when (props.groupStyle) {
        GroupStyle.LineSeparated -> NxSurface(
            SurfaceKind.Chrome, barModifier, shape,
            opacity = props.opacityPct.regionOpacity(), blurDp = props.blurDp.toFloat(),
        ) {
            // The caption buttons run to the window's edge, so the close button sits
            // in the corner, where a maximised window's close is hit by throwing the
            // pointer there. The gutter stays on the side that has none.
            val captionEnd = showControls && !HOST_IS_MAC
            val captionStart = showControls && HOST_IS_MAC
            Row(
                Modifier.fillMaxSize().padding(
                    top = topEdge,
                    start = (if (captionStart) 0.dp else 6.dp) + edge.start,
                    end = (if (captionEnd) 0.dp else 6.dp) + edge.end,
                ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (HOST_IS_MAC) Caption()
                AppGlyph()
                BarDivider()
                SlotRenderer(instance, SlotId("left"), spacing = 4.dp)
                DragLane()
                SlotRenderer(instance, SlotId("right"), spacing = 4.dp)
                RailToggle()
                if (!HOST_IS_MAC) Caption()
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
            if (HOST_IS_MAC && showControls) {
                NxSurface(SurfaceKind.Chrome, Modifier.fillMaxHeight(), shape, opacity = props.opacityPct.regionOpacity(), blurDp = props.blurDp.toFloat()) { Caption() }
            }
            AppGlyph()
            NxSurface(
                SurfaceKind.Chrome, Modifier.fillMaxHeight(), shape,
                opacity = props.opacityPct.regionOpacity(), blurDp = props.blurDp.toFloat(),
            ) {
                Row(Modifier.fillMaxHeight().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    SlotRenderer(instance, SlotId("left"), spacing = 4.dp)
                }
            }
            DragLane()
            NxSurface(
                SurfaceKind.Chrome, Modifier.fillMaxHeight(), shape,
                opacity = props.opacityPct.regionOpacity(), blurDp = props.blurDp.toFloat(),
            ) {
                Row(Modifier.fillMaxHeight().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    SlotRenderer(instance, SlotId("right"), spacing = 4.dp)
                }
            }
            RailToggle()
            if (!HOST_IS_MAC && showControls) {
                NxSurface(SurfaceKind.Chrome, Modifier.fillMaxHeight(), shape, opacity = props.opacityPct.regionOpacity(), blurDp = props.blurDp.toFloat()) { Caption() }
            }
        }
    }
}

/** App-identity mark anchoring the bar's left edge: a crescent moon in the accent
 *  colour, the Celestia/Nexira lunar motif. A fixed chrome glyph (not a slot widget)
 *  so it shows for everyone without a graph migration. */
@Composable
private fun AppGlyph() {
    Symbol(
        icon = NxIcon.DarkMode,
        contentDescription = null,
        modifier = Modifier.padding(start = 10.dp, end = 6.dp),
        tint = NxColor.lead(),
        size = 20.dp,
    )
}

/** Hairline separating the app glyph (identity) from the navigation + breadcrumb
 *  cluster, so the two read as distinct zones rather than one crowded row. */
@Composable
private fun BarDivider() {
    NxVerticalDivider(
        modifier = Modifier.height(18.dp).padding(horizontal = 4.dp),
        color = NxInk.line,
    )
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

/**
 * The right rail's own state: whether it is folded, null until it is folded or opened, when the
 * arrangement's [ShellRightRegionProps.collapsed] stands.
 */
@Serializable
internal data class RailFold(val collapsed: Boolean? = null)
