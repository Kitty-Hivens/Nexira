package dev.hivens.editor.palette

import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import dev.hivens.ui.nx.NxVerticalScrollbar
import androidx.compose.foundation.shape.RoundedCornerShape
import dev.hivens.ui.cursor.dragCursor
import dev.hivens.editor.editorStrings
import dev.hivens.ui.nx.NxBasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.gestures.drag
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.positionChange
import dev.hivens.editor.rememberDockSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.hivens.editor.DocumentEditor
import dev.hivens.editor.dnd.DragController
import dev.hivens.editor.dnd.DropTargetRegistry
import dev.hivens.ui.press.IconButton
import dev.hivens.widget.api.LocalWidgetPreviewer
import dev.hivens.widget.api.widgetLabel
import dev.hivens.widget.api.WidgetDescriptor
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.editor.rememberDockOffset
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.editor.props.PANEL_SHADOW_DP
import dev.hivens.widget.api.LocalWidgetRegistry
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor

// Floating widget palette. Right-edge pinned. Slides in/out with the
// surrounding edit-mode toggle. Sorted alphabetically by displayName
// so the list is a stable reading experience.
@Composable
fun WidgetPalettePanel(
    visible: Boolean,
    onDismiss: () -> Unit,
    controller: DragController,
    registry: DropTargetRegistry,
    editor: DocumentEditor,
    modifier: Modifier = Modifier,
) {
    val s = editorStrings()
    // Read here rather than handed down. The drag state changes on every pointer
    // move, so reading it in the host meant the host's whole body re-ran sixty
    // times a second for a boolean only this panel uses.
    val dimmed = controller.active != null
    val registry0 = LocalWidgetRegistry.current
    // Draggable dock: the header drags this offset (session-scoped).
    val paletteOffset = rememberDockOffset()
    // Wider than the list it replaces: tiles want two columns, and 280 gave them
    // one. Only the default, so a panel somebody has already resized keeps its own.
    val paletteSize   = rememberDockSize(default = 320.dp)
    // Only removable descriptors enter the palette. Non-removable
    // widgets (the auth panel, the three shell regions) are
    // surface-essential: shipping a default layout pins exactly one
    // instance, and the chrome hides the remove button for them. If
    // the palette also exposed them, the user could drop duplicates
    // into arbitrary slots and never be able to remove them.
    val offered = remember(registry0) { registry0.all().values.filter { it.removable } }
    // Each one's name in the person's language, read where the words are, so the list sorts and searches by it.
    val names = offered.associate { it.kind to widgetLabel(it.kind, it.displayName) }
    val nameOf = { d: WidgetDescriptor -> names[d.kind] ?: d.displayName }
    // Whether one can stand where it is dropped is asked of the place it is dropped on, not of the palette: the whole
    // window is arranged at once, so there is no one place to filter by.
    val descriptors = remember(offered, names) { offered.sortedBy { nameOf(it).lowercase() } }
    // Above the search branch: remembered inside it, a query matching nothing
    // takes the host out of the composition and every preview is lost to a typo.
    val previews = LocalWidgetPreviewer.current.rememberHost()
    var query by remember { mutableStateOf("") }
    val filtered = remember(descriptors, query, names) {
        if (query.isBlank()) descriptors
        else descriptors.filter {
            nameOf(it).contains(query, ignoreCase = true) || it.kind.value.contains(query, ignoreCase = true)
        }
    }

    AnimatedVisibility(
        visible  = visible,
        enter    = fadeIn(spring()) + slideInHorizontally(spring(stiffness = Spring.StiffnessMediumLow)) { it },
        exit     = fadeOut(spring()) + slideOutHorizontally(spring(stiffness = Spring.StiffnessMediumLow)) { it },
        modifier = modifier,
    ) {
        NxSurface(
            kind     = SurfaceKind.Popup,
            shape    = NxShapes.sheet,
            shadowDp = PANEL_SHADOW_DP,
            modifier = Modifier
                .graphicsLayer {
                    translationX = paletteOffset.value.x
                    translationY = paletteOffset.value.y
                    // Fade out of the way while a widget is dragged so the drop
                    // zone under the dock stays visible. Folded into this one
                    // layer (not a separate .alpha modifier) so the panel
                    // composites uniformly rather than as banded sub-layers.
                    alpha = if (dimmed) 0.12f else 1f
                }
                .width(paletteSize.width)
                // The panel is anchored to the right edge, so pulling left widens it.
                // Secondary button, because the primary one is already the drag that
                // moves the panel and the drag that lifts a widget out of it.
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type != PointerEventType.Press || !event.buttons.isSecondaryPressed) continue
                            val id = event.changes.first().id
                            event.changes.forEach { it.consume() }
                            drag(id) { change ->
                                paletteSize.resize(-change.positionChange().x.toDp())
                                change.consume()
                            }
                        }
                    }
                }
                .fillMaxHeight()
                .padding(top = 64.dp, bottom = 96.dp, end = 16.dp, start = 0.dp),
        ) {
        Column(Modifier.fillMaxSize()) {
            // Header
            var moving by remember { mutableStateOf(false) }
            Row(
                verticalAlignment     = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier              = Modifier
                    .fillMaxWidth()
                    .dragCursor(moving)
                    .pointerInput(Unit) {
                        // No slop: a header is a handle. detectDragGestures holds the
                        // first few pixels back before it reports anything, which on a
                        // short strip reads as the panel refusing to be grabbed. The
                        // editor's own widget drag starts on the press for this reason.
                        // requireUnconsumed yields to the close button sitting in here.
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = true)
                            // awaitFirstDown answers to any button, and the panel's
                            // own resize is on the secondary one. Before the drag
                            // worked at all this combination did nothing; once it
                            // did, a right-drag started on the header moved the
                            // panel instead of widening it.
                            if (currentEvent.buttons.isSecondaryPressed) return@awaitEachGesture
                            down.consume()
                            try {
                                moving = true
                                drag(down.id) { change ->
                                    // Delta first: positionChange() reports Offset.Zero once
                                    // the change is consumed, so claiming it before reading it
                                    // moves the panel by nothing.
                                    paletteOffset.drag(change.positionChange())
                                    change.consume()
                                }
                            } finally {
                                moving = false
                            }
                        }
                    }
                    .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Symbol(icon = NxIcon.Widgets,
                        contentDescription = null,
                        tint               = NxColor.lead(),
                        modifier           = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    NxText(
                        text       = s.text("editorWidgets"),
                        style      = NxType.titleSmall,
                        color      = NxInk.main,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.width(6.dp))
                    NxText(
                        text  = "${filtered.size}",
                        style = NxType.labelMedium,
                        color = NxInk.quiet,
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Symbol(icon = NxIcon.Close,
                        contentDescription = s.text("editorPaletteHide"),
                        tint               = NxInk.quiet,
                        modifier           = Modifier.size(16.dp),
                    )
                }
            }
            NxText(
                text     = s.text("editorPaletteHint"),
                style    = NxType.labelSmall,
                color    = NxInk.quiet,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 0.dp),
            )
            Spacer(Modifier.height(6.dp))

            if (descriptors.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    NxText(
                        text  = s.text("editorPaletteEmpty"),
                        style = NxType.bodySmall,
                        color = NxInk.quiet,
                    )
                }
            } else {
                PaletteSearchField(query = query, onQueryChange = { query = it })
                Spacer(Modifier.height(6.dp))
                if (filtered.isEmpty()) {
                    Box(
                        modifier         = Modifier.fillMaxWidth().padding(20.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        NxText(
                            text  = s.text("editorPaletteNoMatch"),
                            style = NxType.bodySmall,
                            color = NxInk.quiet,
                        )
                    }
                } else {
                    // Tiles under their own namespace, rather than one alphabetical
                    // column of sixty. The heading is the kind's first segment and
                    // nothing else: a table of pretty names for each prefix would be
                    // a second place the namespaces are written down, and the one
                    // that goes stale when a widget is added under a new one.
                    val groups = remember(filtered) { filtered.groupBy { it.kind.value.substringBefore('.') } }
                    // A bar to drag, as every long list has: sixty tiles are no list to wheel through.
                    val grid = rememberLazyGridState()
                    val hover = remember { MutableInteractionSource() }
                    val hovered by hover.collectIsHoveredAsState()
                    Box(Modifier.fillMaxWidth().weight(1f).hoverable(hover)) {
                    LazyVerticalGrid(
                        columns             = GridCells.Adaptive(TILE_MIN),
                        state               = grid,
                        modifier            = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement   = Arrangement.spacedBy(6.dp),
                    ) {
                        groups.forEach { (namespace, entries) ->
                            item(span = { GridItemSpan(maxLineSpan) }, key = "head:$namespace") {
                                PaletteGroupHeading(namespace, entries.size)
                            }
                            items(items = entries, key = { it.kind.value }) { descriptor ->
                                PaletteItem(
                                    descriptor     = descriptor,
                                    controller     = controller,
                                    registry       = registry,
                                    editor         = editor,
                                    previews       = previews,
                                )
                            }
                        }
                    }
                    NxVerticalScrollbar(
                        state    = grid,
                        revealed = hovered || grid.isScrollInProgress,
                        modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                    )
                    }
                }
            }
        }
        }
    }
}

/**
 * One namespace's heading.
 *
 * The raw first segment in the mono face the kind line already uses, because it
 * IS the kind's first segment and dressing it up as a word would be a claim the
 * grouping cannot back.
 */
@Composable
private fun PaletteGroupHeading(namespace: String, count: Int) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = 8.dp, bottom = 2.dp),
    ) {
        NxText(
            text       = namespace,
            style      = NxType.labelMedium,
            color      = NxInk.quiet,
            fontFamily = NxType.mono,
        )
        Spacer(Modifier.width(6.dp))
        NxText(
            text  = "$count",
            style = NxType.labelSmall,
            color = NxInk.quiet,
        )
    }
}

/**
 * How narrow a tile may get before the grid drops a column.
 *
 * Sized so the panel at its shipped width holds two, and a widened one holds
 * three. At 128 it held one, because the panel's own gutters take it under two
 * columns of that by four points, and one column of tiles is a list with pictures
 * in it rather than a gallery.
 */
internal val TILE_MIN = 104.dp

// Compact search field. Filters the palette by displayName / kind so the
// now-large widget set stays navigable.
@Composable
private fun PaletteSearchField(query: String, onQueryChange: (String) -> Unit) {
    val s = editorStrings()
    NxSurface(
        kind     = SurfaceKind.Field,
        shape    = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        ) {
            Symbol(icon = NxIcon.Search,
                contentDescription = null,
                tint               = NxColor.wash(NxInk.quiet, 0.7f),
                modifier           = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) {
                NxBasicTextField(
                    value         = query,
                    onValueChange = onQueryChange,
                    singleLine    = true,
                    textStyle     = NxType.bodySmall.copy(color = NxInk.main),
                    cursorBrush   = SolidColor(NxColor.lead()),
                    modifier      = Modifier.fillMaxWidth(),
                )
                if (query.isEmpty()) {
                    NxText(
                        text  = s.text("editorPaletteSearch"),
                        style = NxType.bodySmall,
                        color = NxInk.quiet,
                    )
                }
            }
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(22.dp)) {
                    Symbol(icon = NxIcon.Close,
                        contentDescription = null,
                        tint               = NxInk.quiet,
                        modifier           = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}
