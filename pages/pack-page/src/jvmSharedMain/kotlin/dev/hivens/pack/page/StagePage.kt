package dev.hivens.pack.page

import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hivens.pack.ui.kit.StageEdge
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.press.clickable
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxShapes
import dev.hivens.widget.model.Widget
import kotlinx.coroutines.launch

/** The style the page has unless another is chosen, see [StagePage]. */
@Widget(id = "pack.page.stage", enter = "none", removable = false)
@Composable
fun PackPageStageWidget() {
    StagePage(packPageParts() ?: return)
}

/**
 * The pack's picture across the window with its name on it, its launch and its facts under that ([PackHeader]), and the
 * sections on one plane from edge to edge. A section that scrolls folds the picture into a strip first ([HeaderFold]).
 */
@Composable
internal fun StagePage(parts: PackPageParts) {
    val pack = parts.pack
    val fold = remember(pack.id) { HeaderFold() }
    val unfolding = Motion.pageSwap
    val scope = rememberCoroutineScope()
    val unfold: () -> Unit = { val _ = scope.launch { fold.open(unfolding.of()) } }
    // A section shorter than the page has nothing to scroll the header back open with.
    LaunchedEffect(parts.section) { fold.open(unfolding.of()) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val low = maxHeight < LOW_WINDOW
        val narrow = maxWidth < NARROW
        val short = maxHeight < SHORT_WINDOW
        val edge = if (narrow || low) 12.dp else StageEdge
        val tall = if (low) FOLDED_HEADER else (maxHeight * if (short) 0.36f else 0.42f).coerceIn(170.dp, 620.dp)
        fold.range = with(LocalDensity.current) { (tall - FOLDED_HEADER).toPx() }
        Column(Modifier.fillMaxSize().unfoldsByWheel(fold, unfold).nestedScroll(fold)) {
            PackHeader(
                pack = pack,
                size = PackHeaderSize(tall = tall, edge = edge, narrow = narrow, short = short, low = low),
                fold = fold,
                launchControl = parts.launch,
                onUnfold = unfold,
                onOpenSettings = parts::openSettings,
                onOpenFolder = parts::openFolder,
            )
            parts.Note(Modifier.padding(start = edge, end = edge, top = 12.dp))
            // One plane under the sections and their names, from edge to edge, which stays while the section on it changes.
            // The page may stand on a picture somebody chose, and no ink reads on one the theme has never seen.
            NxSurface(SurfaceKind.Panel, modifier = Modifier.fillMaxSize(), shape = RectangleShape) {
                Column {
                    SectionBar(parts, small = narrow || short)
                    parts.Section(Modifier.fillMaxSize().padding(horizontal = edge))
                }
            }
        }
    }
}

/** The sections in the middle of the page, the one on screen a pill in the colour of the text. */
@Composable
private fun SectionBar(parts: PackPageParts, small: Boolean) {
    FlowRow(
        modifier              = Modifier.fillMaxWidth().padding(vertical = if (small) 8.dp else 18.dp),
        horizontalArrangement = Arrangement.spacedBy(if (small) 2.dp else 8.dp, Alignment.CenterHorizontally),
    ) {
        parts.sections.forEach { section ->
            val active = section == parts.section
            val interaction = remember { MutableInteractionSource() }
            val hovered by interaction.collectIsHoveredAsState()
            val ink = NxInk.main
            val tint = if (active) NxColor.page else if (hovered) ink else NxInk.quiet
            Row(
                modifier = Modifier
                    .clip(NxShapes.capsule)
                    .background(if (active) ink else if (hovered) NxColor.wash(ink, 0.1f) else Color.Transparent)
                    .hoverable(interaction)
                    .clickable(interactionSource = interaction, indication = null) { parts.show(section) }
                    .padding(horizontal = if (small) 12.dp else 22.dp, vertical = if (small) 7.dp else 10.dp),
                verticalAlignment     = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (small) 6.dp else 10.dp),
            ) {
                Symbol(section.icon, contentDescription = null, tint = tint, size = if (small) 16.dp else 22.dp)
                NxText(section.title, fontSize = if (small) 14.sp else 18.sp, fontWeight = FontWeight.SemiBold, color = tint, maxLines = 1)
            }
        }
    }
}

/** Below this height the header is a strip with the launch in it, and the rest of the window is the section's. */
private val LOW_WINDOW = 480.dp

/** Below this height, a laptop's, the header is lower and its controls are small, so the section keeps half the page. */
private val SHORT_WINDOW = 860.dp

/** Below this width the page keeps small margins and small controls. */
private val NARROW = 720.dp
