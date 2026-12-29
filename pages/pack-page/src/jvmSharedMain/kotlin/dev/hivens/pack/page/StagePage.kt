package dev.hivens.pack.page

import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.i18n.api.strings
import dev.hivens.pack.page.api.PackPageKeys
import dev.hivens.pack.page.api.PackPageView
import dev.hivens.pack.page.api.PackPageWidgets
import dev.hivens.pack.ui.kit.StageEdge
import dev.hivens.pack.ui.kit.launchAlone
import dev.hivens.pack.ui.kit.rememberLaunchControl
import dev.hivens.packs.api.PackKeys
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.nx.NxIconButton
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.press.clickable
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxShapes
import dev.hivens.widget.api.LocalWidgetRegistry
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetKind
import kotlinx.coroutines.launch

internal val StageKind = WidgetKind("pack.page.stage")

/**
 * The style the page has unless another is chosen.
 *
 * The pack's picture across the window with its name on it, its launch and its facts under that ([PackHeader]), and the
 * sections on one plane from edge to edge. A section that scrolls folds the picture into a strip first ([HeaderFold]). The
 * files and the log are worked in and not looked through, so they have it folded from the start. The sign at the end of the
 * sections folds and opens it, and what was asked of a section stands for it as long as the page is there.
 */
@Widget(id = "pack.page.stage", enter = "none", removable = false)
@Composable
fun PackPageStageWidget() {
    val page = rememberScopedSource(PackPageKeys.Page).valueOrNull() ?: return
    val pack = rememberScopedSource(PackKeys.Library).valueOrNull()?.firstOrNull { it.id == page.pack } ?: return
    val openSettings = rememberScopedCommand(PackPageKeys.OpenSettings)
    val openFolder = rememberScopedCommand(PackKeys.OpenFolder)
    val registry = LocalWidgetRegistry.current
    val fold = remember(pack.id) { HeaderFold() }
    val unfolding = Motion.pageSwap
    val scope = rememberCoroutineScope()
    var asked by rememberSaveable(pack.id) { mutableStateOf(emptyMap<String, Boolean>()) }
    val folded = asked[page.shown] ?: (page.shown in WORKED_IN)
    fold.held = folded
    val turn: (Boolean) -> Unit = { away ->
        asked = asked + (page.shown to away)
        val _ = scope.launch { if (away) fold.fold(unfolding.of()) else fold.open(unfolding.of()) }
    }
    val unfold: () -> Unit = { turn(false) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val low = maxHeight < LOW_WINDOW
        val narrow = maxWidth < NARROW
        val short = maxHeight < SHORT_WINDOW
        val edge = if (narrow || low) 12.dp else StageEdge
        val alone = !low && launchAlone(maxWidth)
        val tall = if (low) FOLDED_HEADER else (maxHeight * if (short) 0.36f else 0.42f).coerceIn(170.dp, 620.dp)
        fold.range = with(LocalDensity.current) { (tall - FOLDED_HEADER).toPx() }
        // A section shorter than the page has nothing to scroll the header back open with, so each begins as it is to stand.
        LaunchedEffect(page.shown, tall) { if (folded) fold.fold(unfolding.of()) else fold.open(unfolding.of()) }
        Column(Modifier.fillMaxSize().unfoldsByWheel(fold, unfold).nestedScroll(fold)) {
            PackHeader(
                pack = pack,
                size = PackHeaderSize(tall = tall, edge = edge, narrow = narrow, short = short, low = low, alone = alone),
                fold = fold,
                launchControl = rememberLaunchControl(pack, rememberScopedSource(AccountKeys.Session).valueOrNull()),
                onUnfold = unfold,
                onOpenSettings = { openSettings?.invoke(Unit) },
                onOpenFolder = { openFolder?.invoke(pack.id) },
            )
            if (page.noted) Box(Modifier.padding(start = edge, end = edge, top = 12.dp)) { registry[PackPageWidgets.Note]?.Render(PackPageWidgets.instance(PackPageWidgets.Note)) }
            // One plane under the sections and their names, from edge to edge, which stays while the section on it changes.
            // The page may stand on a picture somebody chose, and no ink reads on one the theme has never seen.
            NxSurface(SurfaceKind.Panel, modifier = Modifier.fillMaxSize(), shape = RectangleShape) {
                Column {
                    Box(Modifier.fillMaxWidth()) {
                        SectionBar(page, small = narrow || short)
                        // A phone has no room for it beside the names. There a press on the strip opens the header.
                        if (!narrow && !low) {
                            val away = fold.share > 0.5f
                            NxIconButton(
                                if (away) NxIcon.ExpandMore else NxIcon.ExpandLess,
                                strings(PackPageModule.ID).text(if (away) "packHeaderUnfold" else "packHeaderFold"),
                                onClick = { turn(!away) },
                                modifier = Modifier.align(Alignment.CenterEnd).padding(end = edge),
                            )
                        }
                    }
                    Box(Modifier.fillMaxSize().padding(horizontal = edge)) { registry[PackPageWidgets.Section]?.Render(PackPageWidgets.instance(PackPageWidgets.Section)) }
                }
            }
        }
    }
}

/** The sections in the middle of the page, the one on screen a pill in the colour of the text. */
@Composable
private fun SectionBar(page: PackPageView, small: Boolean) {
    val show = rememberScopedCommand(PackPageKeys.ShowSection)
    FlowRow(
        modifier              = Modifier.fillMaxWidth().padding(vertical = if (small) 8.dp else 18.dp),
        horizontalArrangement = Arrangement.spacedBy(if (small) 2.dp else 8.dp, Alignment.CenterHorizontally),
    ) {
        page.sections.forEach { section ->
            val active = section.id == page.shown
            val interaction = remember { MutableInteractionSource() }
            val hovered by interaction.collectIsHoveredAsState()
            val ink = NxInk.main
            val tint = if (active) NxColor.page else if (hovered) ink else NxInk.quiet
            Row(
                modifier = Modifier
                    .clip(NxShapes.capsule)
                    .background(if (active) ink else if (hovered) NxColor.wash(ink, 0.1f) else Color.Transparent)
                    .hoverable(interaction)
                    .clickable(interactionSource = interaction, indication = null) { show?.invoke(section.id) }
                    .padding(horizontal = if (small) 12.dp else 22.dp, vertical = if (small) 7.dp else 10.dp),
                verticalAlignment     = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (small) 6.dp else 10.dp),
            ) {
                Symbol(IconKey.named(section.icon), contentDescription = null, tint = tint, size = if (small) 16.dp else 22.dp)
                NxText(strings(section.module).text(section.label), fontSize = if (small) 14.sp else 18.sp, fontWeight = FontWeight.SemiBold, color = tint, maxLines = 1)
            }
        }
    }
}

/** The sections that are worked in, which take the room of the picture. */
private val WORKED_IN = setOf(PackSection.Files.name, PackSection.Logs.name)

/** Below this height the header is a strip with the launch in it, and the rest of the window is the section's. */
private val LOW_WINDOW = 480.dp

/** Below this height, a laptop's, the header is lower and its controls are small, so the section keeps half the page. */
private val SHORT_WINDOW = 860.dp

/** Below this width the page keeps small margins and small controls. */
private val NARROW = 720.dp
