package dev.hivens.editor.decoration

import dev.hivens.ui.nx.NxText
import dev.hivens.ui.nx.NxPaint
import dev.hivens.ui.theme.NxType
import dev.hivens.i18n.api.Strings
import dev.hivens.ui.cursor.CursorEdge
import dev.hivens.ui.cursor.cursor
import dev.hivens.ui.cursor.dragCursor
import dev.hivens.editor.editorStrings
import dev.hivens.ui.press.TextButton
import dev.hivens.ui.press.clickable
import dev.hivens.widget.api.widgetLabel
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.hivens.editor.EdgeAutoScroll
import dev.hivens.editor.DocumentEditor
import dev.hivens.editor.ShareWithLayersBeneath
import dev.hivens.editor.ResizeBounds
import dev.hivens.editor.ResizeEdge
import dev.hivens.editor.canvasResize
import dev.hivens.editor.guideLeadDp
import dev.hivens.editor.placementDragOffset
import dev.hivens.editor.gridDragCell
import dev.hivens.editor.gridResizeSpan
import dev.hivens.editor.dnd.DragController
import dev.hivens.editor.dnd.DragPayload
import dev.hivens.editor.dnd.DropTargetRegistry
import dev.hivens.editor.dnd.EditFocus
import dev.hivens.editor.dnd.WidgetKey
import dev.hivens.editor.dnd.pressBelongsTo
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.nx.NxAlertDialog
import dev.hivens.ui.nx.NxContextMenu
import dev.hivens.ui.nx.NxMenuItem
import dev.hivens.ui.theme.Motion
import dev.hivens.widget.api.LocalPlacementSlotSizeDp
import dev.hivens.widget.api.LocalGridGeometry
import dev.hivens.widget.api.LocalDocument
import dev.hivens.widget.api.LocalPlacementBounds
import dev.hivens.widget.api.LocalViewport
import dev.hivens.widget.api.WidgetDescriptor
import dev.hivens.widget.model.FlowSpec
import dev.hivens.widget.model.Placement
import dev.hivens.widget.model.anchorDragSignX
import dev.hivens.widget.model.anchorDragSignY
import dev.hivens.widget.model.anchorHorizontalBias
import dev.hivens.widget.model.anchorVerticalBias
import dev.hivens.widget.model.clampPlacementAxis
import dev.hivens.widget.model.parseAnchor
import dev.hivens.widget.model.NodePath
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.ViewportMode
import dev.hivens.widget.model.contentAt
import dev.hivens.widget.model.viewportMode
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.OnFill
import dev.hivens.ui.theme.Status

// Wraps a single widget with edit-mode chrome: whole-body drag surface, resize
// handles while it is the widget meant ([EditFocus]), a faint border outline,
// and a drop indicator drawn on its own edge.
//
// Nothing of it changes the layout: the outline, the guides and the drop
// indicator are drawn over the widget's own bounds, so the arrangement being
// edited is the arrangement as it shows. In a flow the indicator is a bar on the
// leading or the trailing edge, in a placement slot there is none, because an
// insertion index means nothing where position is stored rather than derived.
//
// A widget that holds slots of its own lays its drag surface under what it holds,
// so a press on a widget or a slot inside it reaches that and only a press on
// the container's own body moves the container. A leaf lays it over its content,
// so a press arranges the widget rather than operating it.
//
// The wrapper also reports its own rect, which tells where in its slot a drop
// goes and which widget the pointer is over.
@Composable
fun EditableWidgetChrome(
    path: NodePath,
    index: Int,
    descriptor: WidgetDescriptor,
    instance: WidgetInstance,
    controller: DragController,
    editor: DocumentEditor,
    registry: DropTargetRegistry,
    focus: EditFocus,
    /** The slot's arrangement, and the drop target the host worked out for the drag under way: one answer per frame. */
    flow: FlowSpec?,
    dropTarget: NodePath?,
    dropIndex: Int,
    onRemove: () -> Unit,
    /** Opens the widget's panel, null for a widget that has none to open. */
    onEditProps: (() -> Unit)?,
    onCommitDrop: (committedPointer: Offset) -> Unit,
    content: @Composable () -> Unit,
) {
    val s = editorStrings()
    val haptics = LocalHapticFeedback.current
    val chromeMotionMs = Motion.fade.durationMs
    val key = WidgetKey(path, instance.instanceId)
    val isHovered = focus.hovered == key
    val touchSelected = focus.touched == key
    var widgetWindowBounds by remember { mutableStateOf<Rect?>(null) }
    // The widget's own measured size, unclipped by ancestors. boundsInWindow is
    // intersected with every clipping parent, so a widget bleeding past the content
    // pane reports a cut-down rect; a resize driven off that walked the widget while
    // it was under the panel and only settled once it cleared the clip. The layout
    // size is what the widget actually occupies, which is what the resize needs.
    var widgetLayoutSize by remember { mutableStateOf(Size.Zero) }
    var forceRemoveOpen by remember { mutableStateOf(false) }
    val activeDrag = controller.active
    val isThisDragging = (activeDrag?.payload as? DragPayload.ExistingWidget)
        ?.let { it.source == path && it.instance.instanceId == instance.instanceId } == true

    val isRow = flow?.rowLike == true
    val resizable = flow?.uniformGrid != true
    // A placement slot is one the flow is absent from. Whether it measures in
    // cells or in dp is the lattice geometry's answer, published by the renderer
    // and null when the slot is free.
    val isPlaced = flow == null
    // A widget that holds slots, declared or named by its content: what is inside it gets the press before its own body does.
    val container = descriptor.container
    // Live placement read from inside the long-lived drag gesture: the
    // pointerInput is keyed only on instanceId so it does not restart
    // mid-drag, and without this the gesture would capture a stale start
    // placement on the second drag of the same widget.
    val livePlacement = rememberUpdatedState(instance.placement)
    // Live canvas slot size for the move-clamp (published by SlotRenderer's
    // Canvas branch; Zero outside a Canvas slot disables clamping).
    val liveSlotSize = rememberUpdatedState(LocalPlacementSlotSizeDp.current)
    // The slot's lattice geometry, read live so the long-lived gesture sees the
    // latest values. Null in a free placement slot, where the unit is already the
    // dp. latticeDrag is the in-flight visual translation, committed to a cell on
    // release.
    // Only a placement slot publishes it. A flow inside a container that stands in a lattice reads its parent's, which
    // is not about this widget.
    val gridGeo = rememberUpdatedState(if (isPlaced) LocalGridGeometry.current else null)
    // Same reason, for the values the flow-reorder branch hands on: a gesture that
    // does not restart between drags would announce the position the widget held
    // when it was first dragged, and commit through the host's first drop handler
    // rather than the one built against the layout as it stands.
    val liveIndex = rememberUpdatedState(index)
    val liveInstance = rememberUpdatedState(instance)
    val liveCommitDrop = rememberUpdatedState(onCommitDrop)
    var latticeDrag by remember { mutableStateOf(Offset.Zero) }
    // The page this widget is on, if it is on one, so a drag that reaches the edge
    // scrolls the page under it. One loop per widget, idle between drags.
    val liveViewport = rememberUpdatedState(LocalViewport.current)
    val autoScroll = remember { EdgeAutoScroll { liveViewport.value } }
    val liveDensity = rememberUpdatedState(LocalDensity.current.density)
    LaunchedEffect(autoScroll) { autoScroll.run { liveDensity.value } }
    // Where the widget's own box starts on screen, unclipped, so a pointer the
    // gesture reports in the box's coordinates can be told to the page in window
    // ones. The clipped window rect starts at the viewport's edge once the widget
    // is partly scrolled out, which is exactly when the edge matters.
    var widgetOrigin by remember { mutableStateOf(Offset.Zero) }
    // The axes the placement slot has no end on. A widget attached to the start of
    // one is held off the start and nowhere else, the way the renderer holds it, and
    // on a map, which has no edges at all, every widget counts from the origin.
    val liveBounds = rememberUpdatedState(LocalPlacementBounds.current)
    fun clampSlot(horizontal: Boolean, bias: Float, measured: Float): Float {
        // A map has no edge to hold a widget off, not even a start. Zero is the
        // clamp's own answer for "nothing to hold against", which leaves it free.
        if (liveBounds.value.anchorsIgnored) return 0f
        val unbounded = if (horizontal) liveBounds.value.unboundedX else liveBounds.value.unboundedY
        return if (unbounded && bias == 0f) Float.POSITIVE_INFINITY else measured
    }
    // The corner the renderer counts this widget from: its own, or the origin on a map.
    fun anchorOf(p: Placement?): String =
        if (liveBounds.value.anchorsIgnored) Placement.TOP_START else p?.anchor ?: Placement.TOP_START
    // What this widget says it needs and can use. The gesture is held to it, the
    // renderer bounds by it, and while a handle is down the two extremes are drawn
    // so the range is visible before the drag ends rather than discovered by it.
    val sizing = descriptor.sizing
    val widthBounds = remember(sizing) { ResizeBounds.of(sizing.minWidth, sizing.maxWidth) }
    val heightBounds = remember(sizing) { ResizeBounds.of(sizing.minHeight, sizing.maxHeight) }
    var resizing by remember { mutableStateOf(false) }
    // A placed widget is under the pointer while it moves. One in a flow is drawn as a ghost that hides it.
    var moving by remember { mutableStateOf(false) }
    // Read outside the draw lambda: gridGeo is a State and the guides only apply
    // where the unit is the dp.
    val latticeGeo = gridGeo.value
    // Cursor anchor for the right-click context menu (null = closed).
    var menuAnchor by remember { mutableStateOf<Offset?>(null) }

    // The drop indicator, from the target the host works out once per frame for every widget.
    val slotCount = LocalDocument.current?.contentAt(path)?.widgets?.size ?: 0
    val isLastInSlot = index == slotCount - 1
    val dropInsertionIdx = if (dropTarget == path) dropIndex else -1
    val showIndicatorBefore = !isPlaced && dropInsertionIdx == index
    val showIndicatorAfter  = !isPlaced && isLastInSlot && dropInsertionIdx == slotCount
    val indicatorColor = NxColor.lead()

    // Nesting depth -> subtle border alpha boost. Depth 0 (root surface
    // slot) keeps the original 0.18/0.55 alpha; each level adds 0.06
    // and we clip at 0.40/0.85 so deep stacks stay readable.
    val depthBoost = (path.nested.size * 0.06f).coerceAtMost(0.22f)

    // What the drag ghost shows: the widget's own drawing, recorded as it draws.
    // The ghost used to compose the widget a second time, so for the length of a
    // drag two live copies ran under one instance id. Anything a widget registers
    // by that id, a service a neighbour reads, was taken over by the copy and then
    // withdrawn when it went, leaving the neighbour with nothing to read. A picture
    // of the widget has no effects, and it is the widget as it was drawn, surface
    // locals and all, without carrying them across.
    val contentLayer = rememberGraphicsLayer()

    // Drop this widget's drop-target rect when it leaves composition (deleted /
    // moved): the registry persists across the edit session, so without this a
    // phantom rect keeps winning hit-tests at the widget's old spot.
    DisposableEffect(path, instance.instanceId) {
        onDispose { registry.unregisterWidget(path, instance.instanceId) }
    }

    // Source widget fades to 30% while being dragged -- the ghost is
    // doing the work on top. Once drag ends, we ramp back smoothly.
    val sourceAlpha by animateFloatAsState(
        targetValue   = if (isThisDragging) 0.30f else 1f,
        animationSpec = tween(chromeMotionMs),
        label         = "edit-source-alpha",
    )
    val borderAlpha by animateFloatAsState(
        // Resting outline in edit mode: every widget's bounds must stay legible, since the
        // hover affordance buttons that used to advertise "this is an editable widget" were
        // removed -- without a resting cue the user can't tell a widget from the empty slot
        // around it (and right-clicks / drags then land on the slot). It strengthens under
        // the pointer. Drawn inside the widget's bounds (drawWithContent), so no reflow.
        targetValue   = if (isHovered || touchSelected) 0.55f + depthBoost else 0.22f + depthBoost,
        animationSpec = tween(chromeMotionMs),
        label         = "edit-border-alpha",
    )
    // Captured here because NxColor.lead() is a @Composable read. The draw lambda
    // applies the animated alpha (a snapshot read, so it redraws without recomposing).
    val borderColor = NxColor.lead()
    // The corner the resize pivots on, which is the corner the guides hang from: the origin on a map.
    val guideAnchor = anchorOf(instance.placement)
    val hBiasForGuides = anchorHorizontalBias(parseAnchor(guideAnchor))
    val vBiasForGuides = anchorVerticalBias(parseAnchor(guideAnchor))

    // Being landed on. Free placement lets widgets overlap and will keep letting
    // them, so this is the warning and not a refusal: the border turns while the
    // gesture is live, and where it goes is still the person's call.
    val isOverlapped = key in registry.overlapped
    val overlapColor = NxColor.status(Status.Error)
    val overlapAlpha by animateFloatAsState(
        targetValue   = if (isOverlapped) 0.9f else 0f,
        animationSpec = tween(chromeMotionMs),
        label         = "edit-overlap-alpha",
    )

    // Bordered widget + hover handles. Box-scoped so the AnimatedVisibility
    // buttons use plain BoxScope `.align` -- no this@Column / this@Row
    // qualifier, which lets the outer wrapper be either orientation.
    val widgetBox: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                // A widget in a lattice owns its whole cell: fill it so the hover border and the
                // matchParentSize body overlay cover the cell, not just the (smaller)
                // content -- otherwise a right-click on the empty cell area / gutter falls
                // through to the slot chrome and opens the layout menu. Edit-mode only
                // (the decorator is identity in production, so the cell renders as before).
                .then(if (isPlaced && gridGeo.value != null) Modifier.fillMaxSize() else Modifier)
                // Live lattice-move translation; zero except while dragging in one.
                .graphicsLayer { translationX = latticeDrag.x; translationY = latticeDrag.y }
                // Hover border drawn INSIDE the widget's own bounds (drawWithContent,
                // not Modifier.border on a padded box) so edit mode never reflows the
                // layout -- the old padding(4) + padding(2) added ~12dp per widget and
                // shifted the whole surface down on entering edit mode.
                .drawWithContent {
                    drawContent()
                    val strokePx = 1.dp.toPx()
                    val edge     = strokePx / 2f
                    val radius   = 8.dp.toPx()
                    drawRoundRect(
                        color        = borderColor.copy(alpha = borderAlpha),
                        topLeft      = Offset(edge, edge),
                        size         = Size(size.width - strokePx, size.height - strokePx),
                        cornerRadius = CornerRadius(radius, radius),
                        style        = Stroke(width = strokePx),
                    )
                    // Where the handle may still go, while it is down. Two dashed
                    // rectangles hung off the corner the resize pivots on: the
                    // widget's own floor and its own ceiling. Nothing said where a
                    // drag could stop until it stopped, so the only way to find a
                    // limit was to hit it.
                    // Free placement only. A lattice resizes in whole cells through
                    // gridResizeSpan, which these bounds are not passed to, so a
                    // guide there would draw a limit the gesture does not honour.
                    if (resizing && latticeGeo == null) {
                        val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))
                        val guide = borderColor.copy(alpha = 0.5f)
                        // An axis with no declared limit keeps the widget's own
                        // extent there, so the guide marks one axis without
                        // claiming anything about the other.
                        fun mark(wDp: Float, hDp: Float) {
                            val w = if (wDp.isFinite()) wDp.dp.toPx() else size.width
                            val h = if (hDp.isFinite()) hDp.dp.toPx() else size.height
                            drawRoundRect(
                                color = guide,
                                topLeft = Offset(
                                    guideLeadDp(size.width, w, hBiasForGuides),
                                    guideLeadDp(size.height, h, vBiasForGuides),
                                ),
                                size = Size(w, h),
                                cornerRadius = CornerRadius(radius, radius),
                                style = Stroke(width = 1.dp.toPx(), pathEffect = dash),
                            )
                        }
                        // Only for a limit the widget declared. An axis that said
                        // nothing draws no line there, because the line would be
                        // the editor's own fallback presented as the widget's word.
                        // Per axis, not per guide. ResizeBounds fills an undeclared
                        // floor with the editor's own 48, which is a real limit but
                        // not the widget's word, and drawing it said the column may
                        // be squashed to 48 when nobody had said any such thing.
                        // NaN stands for "said nothing" the way infinity does above.
                        fun floor(declared: Int, bound: Float) = if (declared > 0) bound else Float.NaN
                        if (sizing.minWidth > 0 || sizing.minHeight > 0) {
                            mark(floor(sizing.minWidth, widthBounds.minDp), floor(sizing.minHeight, heightBounds.minDp))
                        }
                        if (sizing.maxWidth > 0 || sizing.maxHeight > 0) {
                            mark(widthBounds.maxDp, heightBounds.maxDp)
                        }
                    }
                    // Over the resting outline rather than instead of it, and
                    // thicker, so the pair being warned about reads at a glance
                    // across a surface where every widget already has a border.
                    if (overlapAlpha > 0f) {
                        val warn = 2.dp.toPx()
                        drawRoundRect(
                            color        = overlapColor.copy(alpha = overlapAlpha),
                            topLeft      = Offset(warn / 2f, warn / 2f),
                            size         = Size(size.width - warn, size.height - warn),
                            cornerRadius = CornerRadius(radius, radius),
                            style        = Stroke(width = warn),
                        )
                    }
                    // Where a drop lands, on this widget's own edge, so showing it moves nothing.
                    if (showIndicatorBefore || showIndicatorAfter) {
                        val bar = 2.dp.toPx()
                        val inset = 4.dp.toPx()
                        fun bar(after: Boolean) = if (isRow) {
                            val x = if (after) size.width - bar else 0f
                            drawRect(indicatorColor, Offset(x, inset), Size(bar, size.height - 2 * inset))
                        } else {
                            val y = if (after) size.height - bar else 0f
                            drawRect(indicatorColor, Offset(inset, y), Size(size.width - 2 * inset, bar))
                        }
                        if (showIndicatorBefore) bar(after = false)
                        if (showIndicatorAfter) bar(after = true)
                    }
                }
                .onGloballyPositioned { coords: LayoutCoordinates ->
                    // Register the widget's own bounds for the drop hit-test.
                    val rect = coords.boundsInWindow()
                    widgetWindowBounds = rect
                    // The unclipped size (coords.size), not the rect, which a clipping
                    // parent may have trimmed. The resize gesture reads this.
                    widgetLayoutSize = Size(coords.size.width.toFloat(), coords.size.height.toFloat())
                    widgetOrigin = coords.positionInWindow()
                    registry.registerWidget(path, instance.instanceId, index, rect)
                },
        ) {
            val drawn: @Composable () -> Unit = {
                Box(
                    Modifier
                        .alpha(sourceAlpha)
                        .drawWithContent {
                            contentLayer.record { this@drawWithContent.drawContent() }
                            drawLayer(contentLayer)
                        }
                        // A container's content lies over its press layer: a press on its empty area goes on to it.
                        .then(if (container) ShareWithLayersBeneath else Modifier),
                ) { content() }
            }
            // A leaf's content lies under its drag surface: a press arranges the widget rather than operating it.
            if (!container) drawn()

            // The whole widget is the drag surface, there is no separate handle. A
            // press anywhere on the body drags the widget: reorder in a flow slot,
            // absolute move in a placement slot. The gesture consumes the press, so
            // a leaf's own controls stay inert while editing: the widget is arranged,
            // not operated. The resize handles sit above it and still take theirs.
            Box(
                Modifier
                    .matchParentSize()
                    .dragCursor(moving)
                    .pointerInput(instance.instanceId, path) {
                        // Right-click detection. The drag gesture below starts with
                        // awaitFirstDown, which fires ONLY on the primary (left) button --
                        // so a bare right-click never reached the widget and fell through to
                        // the slot chrome (which opened the layout menu). Detect the secondary
                        // press with raw events instead, consume it on the Main pass (so the
                        // slot's Final-pass handler sees it consumed and defers), then open the
                        // widget context menu at the cursor.
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull() ?: continue
                                if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed && !change.isConsumed &&
                                    pressBelongsTo(key, registry.widgetForPoint(widgetOrigin + change.position))
                                ) {
                                    change.consume()
                                    menuAnchor = widgetOrigin + change.position
                                }
                            }
                        }
                    }
                    // Keyed on the slot and its orientation as well as the widget:
                    // which branch this gesture takes IS the orientation, and a
                    // slot flipped from a flow to placement under a widget left the
                    // running gesture reordering a lattice. Restarting between drags
                    // costs nothing; mid-drag neither value can change.
                    .pointerInput(instance.instanceId, path, flow) {
                        awaitEachGesture {
                            // requireUnconsumed: yield to the hover affordances
                            // and resize handle stacked above (each consumes its
                            // own press), so resizing does not also drag the body.
                            val down = awaitFirstDown(requireUnconsumed = true)
                            // A press that reached this layer and others is the named widget's, left unconsumed for it.
                            if (!pressBelongsTo(key, registry.widgetForPoint(widgetOrigin + down.position))) return@awaitEachGesture
                            // Claim the press so a tap never reaches the content.
                            down.consume()
                            if (down.type == PointerType.Touch) {
                                focus.touched = key
                                // A finger holding still is the right click: it opens the widget's menu.
                                // Moving cancels the wait and the drag below takes over.
                                if (awaitLongPressOrCancellation(down.id) != null) {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    menuAnchor = widgetOrigin + down.position
                                    waitForUpOrCancellation()
                                    return@awaitEachGesture
                                }
                            }
                            // Escape cuts it short, a frame later, through the same path as a gesture cut off by anything.
                            controller.gesture { gesture ->
                            when {
                                // The lattice branch goes first, because a lattice
                                // slot is also a placement slot and the finer answer
                                // has to win.
                                // Which way a drag moves the number depends on the
                                // corner it is measured from: an offset anchored to
                                // the end edge is an inset, so pulling away from that
                                // edge has to make it larger, not smaller. Without
                                // this the widget walked the wrong way on every axis
                                // whose anchor is not at the start.
                                isPlaced && gridGeo.value != null -> {
                                    val a = anchorOf(livePlacement.value)
                                    val signX = anchorDragSignX(a)
                                    val signY = anchorDragSignY(a)
                                    // Lattice move: follow the pointer live, then commit
                                    // to a cell on release. Nobody else moves: a target
                                    // that collides snaps to the nearest free cell.
                                    val start = livePlacement.value ?: Placement()
                                    var acc = Offset.Zero
                                    var pointer = widgetOrigin + down.position
                                    // The page moving under a held widget is distance the
                                    // widget travels across the lattice, so it is added to
                                    // the drag rather than left behind with the content.
                                    autoScroll.start(pointer) { moved ->
                                        if (gesture.isCut) return@start
                                        acc += moved
                                        latticeDrag = acc
                                    }
                                    // finally, in this branch and the three below: a gesture
                                    // cut off mid-drag, the chrome leaving the composition on
                                    // Esc or Ctrl+E, ran nothing after its drag, and the ghost,
                                    // the hidden cursor and the overlap warning stayed up with
                                    // the editor closed. A cut-off gesture commits nothing.
                                    // This branch and the flow reorder commit on release only.
                                    // The free move and the resize handles write on every
                                    // frame, so they put back the placement they started from.
                                    try {
                                        moving = true
                                        val released = drag(down.id) { change ->
                                            gesture.stopIfCut()
                                            acc += change.positionChange()
                                            pointer += change.positionChange()
                                            autoScroll.move(pointer)
                                            latticeDrag = acc
                                            change.consume()
                                        }
                                        gesture.stopIfCut()
                                        autoScroll.stop()
                                        if (released) {
                                            gridGeo.value?.let { geo ->
                                                val (col, row) = gridDragCell(
                                                    start.x.toInt(), start.y.toInt(),
                                                    acc.x * signX, acc.y * signY, density,
                                                    geo.cellDp, geo.gutterDp, geo.columns, geo.transposed,
                                                )
                                                editor.moveInGrid(path, instance.instanceId, col, row, geo.columns)
                                            }
                                        }
                                    } finally {
                                        moving = false
                                        autoScroll.stop()
                                        latticeDrag = Offset.Zero
                                        editor.closeStep()
                                    }
                                }
                                isPlaced -> {
                                    val a = anchorOf(livePlacement.value)
                                    val signX = anchorDragSignX(a)
                                    val signY = anchorDragSignY(a)
                                    // Free move: apply each frame's delta to the
                                    // current (already-clamped) position and re-seat,
                                    // so dragging past an edge and back responds at
                                    // once -- no dead-zone from an unbounded
                                    // accumulator. canvasDragOffset clamps the output.
                                    val p = livePlacement.value
                                    // Start from where the widget is DRAWN, which the clamp may
                                    // have pulled in off the stored offset. Without it, a drag of
                                    // a widget the shrunk slot had reflowed jumps back to the
                                    // stored spot on the first frame. Sized off the unclipped
                                    // layout, not the (clip-trimmed) window bounds.
                                    val slot0 = liveSlotSize.value
                                    val hBias = anchorHorizontalBias(a)
                                    val vBias = anchorVerticalBias(a)
                                    var curX = clampPlacementAxis(
                                        p?.x ?: 0f, clampSlot(true, hBias, slot0.width), widgetLayoutSize.width / density, hBias,
                                    )
                                    var curY = clampPlacementAxis(
                                        p?.y ?: 0f, clampSlot(false, vBias, slot0.height), widgetLayoutSize.height / density, vBias,
                                    )
                                    var pointer = widgetOrigin + down.position
                                    var wrote = false
                                    var released = false
                                    // The page moved under the held widget: the widget keeps
                                    // to the pointer, which on the page is that much further on.
                                    autoScroll.start(pointer) { moved ->
                                        if (gesture.isCut) return@start
                                        curX += moved.x / density * signX
                                        curY += moved.y / density * signY
                                        editor.offset(path, instance.instanceId, curX, curY)
                                        wrote = true
                                    }
                                    try {
                                        moving = true
                                        val letGo = drag(down.id) { change ->
                                            gesture.stopIfCut()
                                            pointer += change.positionChange()
                                            autoScroll.move(pointer)
                                            val slot = liveSlotSize.value
                                            val wb = widgetWindowBounds
                                            val (nx, ny) = placementDragOffset(
                                                curX, curY,
                                                change.positionChange().x * signX, change.positionChange().y * signY,
                                                density,
                                                slotWDp   = clampSlot(true, hBias, slot.width),
                                                slotHDp   = clampSlot(false, vBias, slot.height),
                                                widgetWDp = widgetLayoutSize.width / density,
                                                widgetHDp = widgetLayoutSize.height / density,
                                                hBias     = anchorHorizontalBias(a),
                                                vBias     = anchorVerticalBias(a),
                                            )
                                            curX = nx
                                            curY = ny
                                            editor.offset(path, instance.instanceId, nx, ny)
                                            wrote = true
                                            // Who this is currently on top of, said while the
                                            // gesture is live. The bounds are a frame behind the
                                            // write, which for a warning colour is close enough
                                            // and costs no extra measurement.
                                            registry.publishOverlap(
                                                wb?.let { registry.overlapping(path, it, instance.instanceId) }.orEmpty(),
                                            )
                                            change.consume()
                                        }
                                        gesture.stopIfCut()
                                        released = letGo
                                    } finally {
                                        moving = false
                                        autoScroll.stop()
                                        registry.publishOverlap(emptySet())
                                        if (wrote && !released) editor.restorePlacement(path, instance.instanceId, p)
                                        editor.closeStep()
                                    }
                                }
                                else -> {
                                    // Flow reorder: drive the existing DnD controller
                                    // once past the touch slop (a tap is swallowed).
                                    val slop = awaitTouchSlopOrCancellation(down.id) { c, _ -> c.consume() }
                                        ?: return@awaitEachGesture
                                    val bounds = widgetWindowBounds ?: return@awaitEachGesture
                                    controller.begin(
                                        payload         = DragPayload.ExistingWidget(path, liveIndex.value, liveInstance.value),
                                        pointerInWindow = widgetOrigin + slop.position,
                                        // Held where it was pressed, not where the slop was crossed: after a fast first move
                                        // the two are a jump apart and the ghost trailed the pointer by it.
                                        pickupOffset    = down.position,
                                        widgetSize      = Offset(bounds.width, bounds.height),
                                        ghost           = { RecordedGhost(contentLayer) },
                                    )
                                    // Accumulated from the start, not re-read from the widget's live bounds each frame: the
                                    // widget moves while it is dragged (the page scrolls under it, a neighbour reflows), and
                                    // a pointer measured against its own origin would report that movement as the person's.
                                    var last = widgetOrigin + slop.position
                                    // Nothing to carry along: the ghost follows the pointer on
                                    // screen, and the drop is read off where the slots are,
                                    // which moves with the page by itself.
                                    autoScroll.start(last) { }
                                    try {
                                        val released = drag(slop.id) { change ->
                                            gesture.stopIfCut()
                                            last += change.positionChange()
                                            autoScroll.move(last)
                                            controller.update(last)
                                            change.consume()
                                        }
                                        gesture.stopIfCut()
                                        autoScroll.stop()
                                        if (released) liveCommitDrop.value(last)
                                    } finally {
                                        autoScroll.stop()
                                        controller.end()
                                    }
                                }
                            }
                            }
                        }
                    },
            )
            // A container's body lies over its drag surface, so what it holds gets the press first.
            if (container) drawn()

            // Resize handles (hover-only). In a placement slot they size the widget,
            // in dp or in whole cells depending on what the slot measures in; in an
            // unwrapped flow SlotRenderer applies the size as an upper bound. They are
            // absent from a uniform wrapped flow, which sizes its own cells and would
            // take the number without ever reading it. Each seizes the measured px as
            // the baseline when the stored size is 0 (intrinsic) so the first drag
            // does not jump from nothing.
            //
            // Eight of them, not one. The lone bottom-right corner could only grow a
            // widget down and to the right, so pulling the left edge in meant moving
            // the widget and then resizing it and then moving it back, and there was
            // no way at all to grow it upward from where it sat.
            //
            // A lattice keeps the single corner. Its unit is a whole cell and its
            // move and its resize are separate model operations that each refuse to
            // disturb a neighbour, so a leading edge there is a different gesture
            // rather than the same one mirrored. Free placement is what the shell
            // ships and what this is for.
            // A flow decides where a widget starts, so only the trailing edges, which change its size, are offered there.
            val edges = when {
                gridGeo.value != null -> listOf(ResizeEdge.SouthEast)
                !isPlaced -> if (isRow) listOf(ResizeEdge.East) else listOf(ResizeEdge.South, ResizeEdge.SouthEast, ResizeEdge.East)
                else -> ResizeEdge.entries
            }
            edges.forEach { edge ->
                AnimatedVisibility(
                    visible  = (isHovered || touchSelected) && resizable,
                    enter    = fadeIn(tween(chromeMotionMs)),
                    exit     = fadeOut(tween(chromeMotionMs)),
                    modifier = Modifier.align(edge.alignment()).padding(2.dp),
                ) {
                    // The handle's own place on screen, for telling the page where the
                    // pointer is: the press is reported in the handle's coordinates.
                    var handleOrigin by remember { mutableStateOf(Offset.Zero) }
                    // What is drawn stays what a pointer sees. A finger gets a larger area to press,
                    // never a larger handle, and never one bigger than a share of the widget, or on
                    // a small widget the handles would be most of it.
                    val fingerOnly = touchSelected && !isHovered
                    val visual = edge.handleSize()
                    val hit = if (fingerOnly) {
                        edge.fingerSize(visual, DpSize((widgetLayoutSize.width / liveDensity.value).dp, (widgetLayoutSize.height / liveDensity.value).dp))
                    } else {
                        visual
                    }
                    val handleColour = NxColor.lead().copy(alpha = if (edge.isCorner()) 0.85f else 0.6f)
                    NxPaint(
                        color    = if (fingerOnly) Color.Transparent else handleColour,
                        shape    = RoundedCornerShape(4.dp),
                        modifier = Modifier
                            .size(hit)
                            .onGloballyPositioned { handleOrigin = it.positionInWindow() }
                            .cursor(edge.pulled())
                            .pointerInput(instance.instanceId, edge) {
                                // Custom gesture (not detectDragGestures) so the press
                                // is consumed -- otherwise the body drag overlay also
                                // claims it and the widget jumps / size resets on the
                                // next drag. Start geometry is read live each gesture.
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    down.consume()
                                    resizing = true
                                    val p = livePlacement.value
                                    val geo = gridGeo.value
                                    val anchor = anchorOf(p)
                                    val slot0 = liveSlotSize.value
                                    // The drawn box at the start of the gesture, sized off the
                                    // unclipped layout so a widget under the panel is not measured
                                    // by its clipped sliver. A placement size is a ceiling the
                                    // renderer draws under, so what is on screen is what the handle
                                    // sits on and what the origin has to track.
                                    val startDrawnW = widgetLayoutSize.width / density
                                    val startDrawnH = widgetLayoutSize.height / density
                                    // Kept unchanged for the axis the handle does not touch, so a side
                                    // handle never rewrites the other axis to a measured number.
                                    val startClaimW = p?.width ?: 0f
                                    val startClaimH = p?.height ?: 0f
                                    // Start from the offset the widget is DRAWN at, which the clamp
                                    // may have pulled in off the stored one when the slot is narrow.
                                    // Off the raw stored offset the handle sat where the widget was
                                    // drawn but the maths ran from where it was recorded, and the
                                    // two disagreeing walked the widget across the slot.
                                    val startX = clampPlacementAxis(
                                        p?.x ?: 0f, clampSlot(true, anchorHorizontalBias(anchor), slot0.width), startDrawnW, anchorHorizontalBias(anchor),
                                    )
                                    val startY = clampPlacementAxis(
                                        p?.y ?: 0f, clampSlot(false, anchorVerticalBias(anchor), slot0.height), startDrawnH, anchorVerticalBias(anchor),
                                    )
                                    var accX = 0f
                                    var accY = 0f
                                    var wrote = false
                                    var released = false
                                    fun apply() {
                                        wrote = true
                                        if (geo != null) {
                                            // One gesture, two units: a lattice slot sizes in
                                            // whole cells, so the same drag quantises instead
                                            // of writing a dp extent.
                                            val (cw, ch) = gridResizeSpan(
                                                (p?.width ?: 1f).toInt().coerceAtLeast(1),
                                                (p?.height ?: 1f).toInt().coerceAtLeast(1),
                                                accX, accY, density,
                                                geo.cellDp, geo.gutterDp, geo.columns, geo.transposed,
                                            )
                                            editor.resizeInGrid(path, instance.instanceId, cw, ch, geo.columns)
                                        } else {
                                            val slot = liveSlotSize.value
                                            // Read live off the unclipped layout: the widget
                                            // re-lays-out under each write, so this is the size it
                                            // draws at now, which tells a widget that fills its claim
                                            // apart from one capped by its content.
                                            val live = widgetLayoutSize
                                            val r = canvasResize(
                                                edge          = edge,
                                                startXDp      = startX,
                                                startYDp      = startY,
                                                startDrawnWDp = startDrawnW,
                                                startDrawnHDp = startDrawnH,
                                                liveDrawnWDp  = live.width / density,
                                                liveDrawnHDp  = live.height / density,
                                                startClaimWDp = startClaimW,
                                                startClaimHDp = startClaimH,
                                                accumXPx      = accX,
                                                accumYPx      = accY,
                                                density       = density,
                                                slotWDp       = slot.width,
                                                slotHDp       = slot.height,
                                                hBias         = anchorHorizontalBias(anchor),
                                                vBias         = anchorVerticalBias(anchor),
                                                widthBounds   = widthBounds,
                                                heightBounds  = heightBounds,
                                            )
                                            // One write, so the offset and the size cannot
                                            // land a frame apart and the history sees one step.
                                            // In a flow only the size: where it starts is the flow's.
                                            if (isPlaced) editor.bounds(path, instance.instanceId, r.x, r.y, r.w, r.h)
                                            else editor.size(path, instance.instanceId, r.w, r.h)
                                            registry.publishOverlap(
                                                widgetWindowBounds
                                                    ?.let { registry.overlapping(path, it, instance.instanceId) }
                                                    .orEmpty(),
                                            )
                                        }
                                    }
                                    var pointer = handleOrigin + down.position
                                    controller.gesture { gesture ->
                                    // A handle pulled to the edge of a page grows the widget
                                    // on past it, by as far as the page moved under it.
                                    autoScroll.start(pointer) { moved ->
                                        if (gesture.isCut) return@start
                                        accX += moved.x
                                        accY += moved.y
                                        apply()
                                    }
                                    try {
                                        val letGo = drag(down.id) { change ->
                                            gesture.stopIfCut()
                                            accX += change.positionChange().x
                                            accY += change.positionChange().y
                                            pointer += change.positionChange()
                                            autoScroll.move(pointer)
                                            apply()
                                            change.consume()
                                        }
                                        gesture.stopIfCut()
                                        released = letGo
                                    } finally {
                                        autoScroll.stop()
                                        resizing = false
                                        registry.publishOverlap(emptySet())
                                        if (wrote && !released) editor.restorePlacement(path, instance.instanceId, p)
                                        editor.closeStep()
                                    }
                                    }
                                }
                            },
                    ) {
                        // Only a corner carries the glyph. On a side strip six points
                        // wide it would be a smudge, and the strip's own shape already
                        // says which way it pulls.
                        val glyph: @Composable () -> Unit = {
                            if (edge.isCorner()) {
                                Symbol(icon = NxIcon.OpenInFull,
                                    contentDescription = null,
                                    tint               = NxColor.on(NxColor.lead()),
                                    modifier           = Modifier.size(10.dp).padding(0.dp),
                                )
                            }
                        }
                        if (fingerOnly) {
                            Box(Modifier.fillMaxSize(), contentAlignment = edge.alignment()) {
                                Box(
                                    Modifier.size(visual).clip(RoundedCornerShape(4.dp)).background(handleColour),
                                    contentAlignment = Alignment.Center,
                                ) { glyph() }
                            }
                        } else {
                            glyph()
                        }
                    }
                }
            }
        }
    }

    widgetBox()

    // Right-click context menu (replaces the old hover affordance buttons): the
    // widget's actions, anchored at the cursor. Any secondary press opens it,
    // drag or no drag.
    menuAnchor?.let { anchor ->
        NxContextMenu(anchorInWindow = anchor, expanded = true, onDismissRequest = { menuAnchor = null }) {
            WidgetContextMenuContent(
                isPlaced       = isPlaced,
                anchorsIgnored = liveBounds.value.anchorsIgnored,
                removable      = descriptor.removable,
                path           = path,
                instanceId     = instance.instanceId,
                editor         = editor,
                onConfigure    = onEditProps?.let { open -> { menuAnchor = null; open() } },
                onRemove       = { menuAnchor = null; onRemove() },
                onForceRemove  = { menuAnchor = null; forceRemoveOpen = true },
                onClose        = { menuAnchor = null },
            )
        }
    }

    if (forceRemoveOpen) {
        val container = NxColor.depth(NxColor.floating)
        OnFill(container) {
            NxAlertDialog(
                onDismissRequest  = { forceRemoveOpen = false },
                paneTitle         = s.text("editorForceRemoveTitle"),
                containerColor    = container,
                titleContentColor = NxInk.main,
                textContentColor  = NxInk.quiet,
                title             = { NxText(s.text("editorForceRemoveTitle")) },
                text              = {
                    NxText(
                        text = s.text("editorForceRemoveBody", widgetLabel(descriptor.kind, descriptor.displayName)),
                        style = NxType.bodyMedium,
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        forceRemoveOpen = false
                        onRemove()
                    }) { NxText(s.text("editorDelete"), color = NxColor.status(Status.Error)) }
                },
                dismissButton = {
                    TextButton(onClick = { forceRemoveOpen = false }) { NxText(s.text("editorCancel")) }
                },
            )
        }
    }
}

// The widget's right-click context menu body (replaces the old hover affordance
// buttons): configure, then in a placement slot the corner it hangs from and its
// layer, then remove or force-remove. Reads the graph live for the z bounds and
// for the current anchor; each item closes the menu.
@Composable
private fun WidgetContextMenuContent(
    isPlaced: Boolean,
    anchorsIgnored: Boolean,
    removable: Boolean,
    path: NodePath,
    instanceId: String,
    editor: DocumentEditor,
    onConfigure: (() -> Unit)?,
    onRemove: () -> Unit,
    onForceRemove: () -> Unit,
    onClose: () -> Unit,
) {
    val s = editorStrings()
    if (onConfigure != null) NxMenuItem(s.text("editorConfigure")) { onConfigure() }
    // Only where something moves: in a slot that does not, a widget is already
    // where it stays, and the item would do nothing anybody could see.
    val slot = LocalDocument.current?.contentAt(path)
    if (slot != null && slot.viewportMode != ViewportMode.Static) {
        val pinned = slot.widgets.firstOrNull { it.instanceId == instanceId }?.placement?.pinned == true
        NxMenuItem(if (pinned) s.text("editorUnpin") else s.text("editorPin")) {
            editor.pinned(path, instanceId, !pinned); onClose()
        }
    }
    if (isPlaced) {
        // The corner an offset is measured from. It is the whole reason a widget
        // parked at the bottom right survives a window that grows, and until now
        // the only way to set it was to edit the layout file by hand.
        val current = parseAnchor(slot?.widgets?.firstOrNull { it.instanceId == instanceId }?.placement?.anchor ?: Placement.TOP_START)
        // Not on a map: every widget there counts from the plane's origin, so a
        // corner picked here would change nothing anybody could see.
        if (!anchorsIgnored) {
            NxText(
                text     = s.text("editorAnchorTitle"),
                style    = NxType.labelSmall,
                color    = NxInk.quiet,
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 2.dp),
            )
            AnchorGrid(current) { editor.anchor(path, instanceId, it); onClose() }
        }
        NxMenuItem(s.text("editorToFront")) {
            val maxZ = slot?.widgets?.maxOfOrNull { it.placement?.z ?: 0 } ?: 0
            editor.z(path, instanceId, maxZ + 1); onClose()
        }
        NxMenuItem(s.text("editorToBack")) {
            val minZ = slot?.widgets?.minOfOrNull { it.placement?.z ?: 0 } ?: 0
            editor.z(path, instanceId, minZ - 1); onClose()
        }
    }
    if (removable) NxMenuItem(s.text("editorDelete")) { onRemove() }
    else NxMenuItem(s.text("editorForceRemove")) { onForceRemove() }
}

/**
 * The nine corners, as nine corners.
 *
 * They were nine rows, which put thirteen items in one context menu and pushed it
 * off the bottom of the screen. A grid is also the shape of the thing being
 * chosen: the cell you press is where the widget goes, so the position carries
 * the meaning and the names are left to carry it for a screen reader.
 */
@Composable
private fun AnchorGrid(current: String, onPick: (String) -> Unit) {
    val s = editorStrings()
    Column(
        modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Placement.ANCHORS.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { anchor ->
                    val selected = anchor == current
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                if (selected) NxColor.wash(NxColor.lead(), 0.22f)
                                else NxColor.wash(NxInk.quiet, 0.1f),
                            )
                            .border(
                                width = 1.dp,
                                color = if (selected) NxColor.lead()
                                else NxInk.line,
                                shape = RoundedCornerShape(6.dp),
                            )
                            .clickable { onPick(anchor) }
                            .semantics { contentDescription = anchorLabel(anchor, s) },
                    )
                }
            }
        }
    }
}

private fun anchorLabel(anchor: String, s: Strings): String = when (anchor) {
    Placement.TOP_START -> s.text("editorAnchorTopStart")
    Placement.TOP_CENTER -> s.text("editorAnchorTopCenter")
    Placement.TOP_END -> s.text("editorAnchorTopEnd")
    Placement.CENTER_START -> s.text("editorAnchorCenterStart")
    Placement.CENTER -> s.text("editorAnchorCenter")
    Placement.CENTER_END -> s.text("editorAnchorCenterEnd")
    Placement.BOTTOM_START -> s.text("editorAnchorBottomStart")
    Placement.BOTTOM_CENTER -> s.text("editorAnchorBottomCenter")
    else -> s.text("editorAnchorBottomEnd")
}

/** The widget as [layer] last recorded it, at the size it was drawn. */
@Composable
private fun RecordedGhost(layer: GraphicsLayer) {
    val size = with(LocalDensity.current) { DpSize(layer.size.width.toDp(), layer.size.height.toDp()) }
    Spacer(Modifier.size(size).drawBehind { drawLayer(layer) })
}

// ── Resize handles ───────────────────────────────────────────────────

/** Where on the widget's border a handle for this edge sits. */
private fun ResizeEdge.alignment(): Alignment = when (this) {
    ResizeEdge.North     -> Alignment.TopCenter
    ResizeEdge.South     -> Alignment.BottomCenter
    ResizeEdge.West      -> Alignment.CenterStart
    ResizeEdge.East      -> Alignment.CenterEnd
    ResizeEdge.NorthWest -> Alignment.TopStart
    ResizeEdge.NorthEast -> Alignment.TopEnd
    ResizeEdge.SouthWest -> Alignment.BottomStart
    ResizeEdge.SouthEast -> Alignment.BottomEnd
}

/** True for a handle that moves both axes at once. */
private fun ResizeEdge.isCorner(): Boolean = h != 0 && v != 0

/**
 * A corner is a square and a side is a strip lying along the edge it pulls, so
 * the shape says which way it moves before the cursor does.
 */
private fun ResizeEdge.handleSize(): DpSize = when {
    isCorner() -> DpSize(14.dp, 14.dp)
    h != 0     -> DpSize(6.dp, 24.dp)
    else       -> DpSize(24.dp, 6.dp)
}

/**
 * The area a finger gets for a handle drawn at [visual]: about a fingertip across, but at most a
 * third of the widget on a corner and half along a side, and never below the drawn size.
 */
private fun ResizeEdge.fingerSize(visual: DpSize, widget: DpSize): DpSize {
    val across = 40.dp
    val along = 56.dp
    fun fit(want: androidx.compose.ui.unit.Dp, share: androidx.compose.ui.unit.Dp, floor: androidx.compose.ui.unit.Dp) =
        want.coerceAtMost(share).coerceAtLeast(floor)
    return when {
        isCorner() -> DpSize(
            fit(across, widget.width / 3, visual.width),
            fit(across, widget.height / 3, visual.height),
        )
        h != 0 -> DpSize(fit(20.dp, widget.width / 3, visual.width), fit(along, widget.height / 2, visual.height))
        else   -> DpSize(fit(along, widget.width / 2, visual.width), fit(20.dp, widget.height / 3, visual.height))
    }
}

private fun ResizeEdge.pulled(): CursorEdge = when (this) {
    ResizeEdge.North -> CursorEdge.North
    ResizeEdge.South -> CursorEdge.South
    ResizeEdge.West -> CursorEdge.West
    ResizeEdge.East -> CursorEdge.East
    ResizeEdge.NorthWest -> CursorEdge.NorthWest
    ResizeEdge.NorthEast -> CursorEdge.NorthEast
    ResizeEdge.SouthWest -> CursorEdge.SouthWest
    ResizeEdge.SouthEast -> CursorEdge.SouthEast
}
