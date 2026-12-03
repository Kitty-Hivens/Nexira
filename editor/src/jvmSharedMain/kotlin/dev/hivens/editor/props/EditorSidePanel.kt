package dev.hivens.editor.props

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
import androidx.compose.foundation.gestures.drag
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.hivens.ui.cursor.dragCursor
import dev.hivens.editor.editorStrings
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.press.IconButton
import dev.hivens.ui.surface.NxSurface
import dev.hivens.editor.rememberDockOffset
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.surface.SurfaceKind

/**
 * The editor's right-edge panel frame: a solid popup 320 wide, sliding in from the
 * edge, with a header that drags it off the edge and closes it.
 *
 * One frame for every panel about a whole thing rather than one widget, so a
 * region's settings and the widget modules sit in the same place
 * and move the same way.
 */
@Composable
internal fun EditorSidePanel(
    visible: Boolean,
    title: String,
    icon: IconKey,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    AnimatedVisibility(
        visible  = visible,
        enter    = fadeIn(spring()) + slideInHorizontally(spring(stiffness = Spring.StiffnessMediumLow)) { it },
        exit     = fadeOut(spring()) + slideOutHorizontally(spring(stiffness = Spring.StiffnessMediumLow)) { it },
        modifier = modifier,
    ) {
        val s = editorStrings()
        // Draggable dock: the header drags this offset (session-scoped), like the
        // widget palette, so the panel can be pulled off the right edge.
        val offset = rememberDockOffset()
        NxSurface(
            // A popup: solid and above everything, so a settings panel stays
            // readable and does not composite with the layers it floats over.
            kind     = SurfaceKind.Popup,
            shape    = NxShapes.sheet,
            shadowDp = PANEL_SHADOW_DP,
            modifier = Modifier
                .graphicsLayer { translationX = offset.value.x; translationY = offset.value.y }
                .width(320.dp)
                .fillMaxHeight()
                .padding(top = 64.dp, bottom = 96.dp, end = 16.dp),
        ) {
        Column(Modifier.fillMaxSize()) {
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
                            down.consume()
                            try {
                                moving = true
                                drag(down.id) { change ->
                                    // Delta first: positionChange() reports Offset.Zero once
                                    // the change is consumed, so claiming it before reading it
                                    // moves the panel by nothing.
                                    offset.drag(change.positionChange())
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
                    Symbol(icon = icon,
                        contentDescription = null,
                        tint               = NxColor.lead(),
                        modifier           = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    NxText(
                        text       = title,
                        style      = NxType.titleSmall,
                        color      = NxInk.main,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Symbol(icon = NxIcon.Close,
                        contentDescription = s.text("editorClose"),
                        tint               = NxInk.quiet,
                        modifier           = Modifier.size(16.dp),
                    )
                }
            }

            Column(
                modifier            = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content             = content,
            )
        }
        }
    }
}
