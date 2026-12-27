package dev.hivens.home.page

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.i18n.api.strings
import dev.hivens.pack.page.api.PackPage
import dev.hivens.pack.ui.kit.BigLaunch
import dev.hivens.pack.ui.kit.NameCover
import dev.hivens.pack.ui.kit.PackColours
import dev.hivens.pack.ui.kit.PackFacts
import dev.hivens.pack.ui.kit.PendingUpdateBadge
import dev.hivens.pack.ui.kit.SquareAction
import dev.hivens.pack.ui.kit.StageControl
import dev.hivens.pack.ui.kit.StageControlSmall
import dev.hivens.pack.ui.kit.StageEdge
import dev.hivens.pack.ui.kit.coverSeed
import dev.hivens.pack.ui.kit.launchAlone
import dev.hivens.pack.ui.kit.rememberLaunchControl
import dev.hivens.pack.ui.kit.stageEdge
import dev.hivens.packs.api.PackKeys
import dev.hivens.packs.api.PackView
import dev.hivens.pages.api.PagesKeys
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.nx.Picture
import dev.hivens.ui.press.clickable
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxMedia
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.familyForText
import dev.hivens.widget.api.LocalViewportExtent
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import kotlin.math.roundToInt

/**
 * The packs played last on a shelf, and the one picked of them on stage: its picture stands wide among the narrow ones,
 * its colours fill the ground behind and run down into the page, and under it are its launch and its facts. The rest of
 * the home follows the pick ([HomeKeys.Picked]). In a low window all of it is smaller, so its launch is seen without
 * scrolling to it.
 */
@Widget(
    id = "home.stage",
    enter = "fade",
    displayName = "widget.home.stage",
    minWidth = 320, minHeight = 280,
    maxHeight = AS_TALL_AS_IT_IS,
    needs = ["nav.show", "packs.library", "pack.launch", HomeKeys.PICKED_ID, HomeKeys.PICK_ID],
)
@Composable
fun HomeStage(instance: WidgetInstance) {
    val all = rememberScopedSource(PackKeys.Library).valueOrNull() ?: return
    if (all.isEmpty()) return
    val packs = remember(all) { all.sortedWith(RecentFirst).take(SHELF) }
    val asked = rememberScopedSource(HomeKeys.Picked).valueOrNull()
    val picked = packs.firstOrNull { it.id == asked } ?: packs.first()
    val pick = rememberScopedCommand(HomeKeys.Pick) ?: return
    val show = rememberScopedCommand(PagesKeys.Show) ?: return
    val openFolder = rememberScopedCommand(PackKeys.OpenFolder)
    val session = rememberScopedSource(AccountKeys.Session).valueOrNull()
    val s = strings(HomePageModule.ID)

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val edge = stageEdge(maxWidth)
        val low = lowScreen()
        val narrow = maxWidth < 720.dp
        val small = narrow || low
        val tall = if (low) (LocalViewportExtent.current.height * 0.34f).coerceAtLeast(96.dp) else (maxWidth * 0.2f).coerceIn(190.dp, 460.dp)
        val wide = minOf(tall * 1.9f, maxWidth - edge * 2)
        val gap = if (low) 12.dp else 18.dp
        Crossfade(picked, Modifier.matchParentSize(), animationSpec = Motion.pageSwap.of(), label = "stage") { Ground(it) }
        Column(Modifier.padding(top = if (low) 12.dp else 28.dp, bottom = if (low) 12.dp else 20.dp), verticalArrangement = Arrangement.spacedBy(gap)) {
            val shelf = rememberScrollState()
            BandTitle(s.text("homeStageTitle"), shelf = shelf.takeUnless { narrow }, ink = NxMedia.ink, edge = edge)
            Covers(packs, picked, shelf, tall, wide, edge) { if (it.id == picked.id) show(PackPage.show(it.id)) else pick(it.id) }
            Column(Modifier.padding(horizontal = edge), verticalArrangement = Arrangement.spacedBy(gap)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    NxText(
                        picked.name,
                        Modifier.weight(1f, fill = false),
                        fontFamily = familyForText(picked.name),
                        fontSize = if (small) 26.sp else 38.sp,
                        fontWeight = FontWeight.Bold,
                        color = NxMedia.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    PendingUpdateBadge(picked.id)
                }
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(36.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                    // The least of the facts is left out before one of them stands alone on a line of its own.
                    maxLines = if (narrow) Int.MAX_VALUE else 1,
                ) {
                    val side = if (small) StageControlSmall else StageControl
                    val alone = launchAlone(this@BoxWithConstraints.maxWidth)
                    val launch = rememberLaunchControl(picked, session)
                    if (alone) BigLaunch(launch, Modifier.fillMaxWidth(), side)
                    Row(if (narrow && !alone) Modifier.fillMaxWidth() else Modifier, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (!alone) BigLaunch(launch, if (narrow) Modifier.weight(1f) else Modifier, side)
                        SquareAction(IconKey.named("arrow_forward"), s.text("homeStageOpen"), { show(PackPage.show(picked.id)) }, size = side)
                        if (openFolder != null) SquareAction(NxIcon.FolderOpen, s.text("homeStageFolder"), { openFolder(picked.id) }, size = side)
                    }
                    PackFacts(picked.lastPlayedEpochSecond, picked.playtimeSeconds, picked.gameVersion, picked.loader, picked.loaderVersion, picked.packVersion, small = small)
                }
            }
        }
    }
}

/**
 * What stands behind the stage: the colours of the picked pack under a dark layer that keeps the text readable. On a dark page they run
 * down into it, and on a light one they end where the stage does, since what is written there is light.
 */
@Composable
private fun Ground(pack: PackView) {
    val page = NxColor.page
    val shade = if (page.luminance() < 0.5f) {
        arrayOf(0f to NxMedia.scrim.copy(alpha = 0.34f), 0.55f to NxMedia.scrim.copy(alpha = 0.4f), 0.8f to lerp(NxMedia.scrim, page, 0.5f).copy(alpha = 0.8f), 1f to page)
    } else {
        arrayOf(0f to NxMedia.scrim.copy(alpha = 0.34f), 0.55f to NxMedia.scrim.copy(alpha = 0.46f), 1f to NxMedia.scrim.copy(alpha = 0.74f))
    }
    Box(Modifier.fillMaxSize()) {
        PackColours(coverSeed(pack), pack.bannerUrl, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(*shade)))
    }
}

/**
 * The shelf itself, with [picked] at its start. One pack grows as another shrinks, so where the picked one ends up is known
 * before either has moved, and the shelf goes there in the same time as they take. Asked to scroll to a card while the
 * cards change under it, a list ran after a place that moved.
 */
@Composable
internal fun Covers(packs: List<PackView>, picked: PackView, shelf: ScrollState, tall: Dp, wide: Dp, edge: Dp = StageEdge, onClick: (PackView) -> Unit) {
    val slim = tall * SLIM
    val step = with(LocalDensity.current) { (slim + CoverGap).toPx() }
    val shares = remember { CoverShares(picked.id) }
    val place = (packs.indexOf(picked) * step).roundToInt()
    val move = Motion.panelSlide
    val held = remember(shelf) { HeldAtPick(shelf) }
    // Apart from the shelf, whose place may change while the covers are still on their way.
    LaunchedEffect(picked.id) { shares.goTo(picked.id, move.of()) }
    LaunchedEffect(held) { held.watch() }
    LaunchedEffect(held, picked.id, place) { held.hold(picked.id, place, move.of()) }
    Row(
        Modifier.fillMaxWidth().draggedByMouse(shelf).horizontalScroll(shelf).padding(horizontal = edge),
        horizontalArrangement = Arrangement.spacedBy(CoverGap),
    ) {
        packs.forEach { pack ->
            key(pack.id) { Cover(pack, tall, { lerp(slim, wide, shares.of(pack.id)) }, picked = pack.id == picked.id) { onClick(pack) } }
        }
    }
}

/** How much of the way from slim to wide each cover has gone. They come to one together at every moment, so the shelf keeps its length. */
private class CoverShares(first: String) {
    private var from by mutableStateOf(mapOf(first to 1f))
    private var to by mutableStateOf(first)
    private var gone by mutableFloatStateOf(1f)

    fun of(id: String): Float {
        val start = from[id] ?: 0f
        return start + ((if (id == to) 1f else 0f) - start) * gone
    }

    suspend fun goTo(id: String, spec: AnimationSpec<Float>) {
        if (id == to) return
        // From where each one is now, so a pick made while the last one still moves goes on from there.
        val now = (from.keys + to).associateWith(::of).filterValues { it > 0f }
        from = now
        to = id
        gone = 0f
        animate(0f, 1f, animationSpec = spec) { value, _ -> gone = value }
    }
}

/**
 * Keeps [shelf] at the pick while its place moves with the size of the window and the order of the packs, until a person
 * scrolls it somewhere else. The next pick takes it back.
 */
private class HeldAtPick(private val shelf: ScrollState) {
    private var pick: String? = null
    private var place = 0

    /** Whether the shelf stands at the pick or is on its way there. */
    private var there = true
    private var onItsWay = false

    /** How many of the moves going on are made from here. A new one starts before the one it takes over from has ended. */
    private var own by mutableIntStateOf(0)

    /** Holds the shelf at [to], the place of the pack [id], for as long as it runs. Only a pick is seen on its way there. */
    suspend fun hold(id: String, to: Int, spec: AnimationSpec<Float>) {
        place = to
        if (id != pick) {
            onItsWay = pick != null
            there = true
            pick = id
        }
        if (onItsWay && there) move { shelf.animateScrollTo(to, spec) }
        onItsWay = false
        // The last packs stand as far as the shelf goes, which the window's width moves too.
        snapshotFlow { shelf.maxValue }.collect { if (there) move { val _ = shelf.scrollTo(to) } }
    }

    /** Follows where a person leaves the shelf. */
    suspend fun watch() {
        snapshotFlow { shelf.isScrollInProgress && own == 0 }.collect { byHand ->
            there = !byHand && (there || shelf.value == place.coerceAtMost(shelf.maxValue))
        }
    }

    private suspend fun move(scroll: suspend () -> Unit) {
        own++
        try {
            scroll()
        } finally {
            own--
        }
    }
}

/** A pack on the shelf, as wide as [width] says at the moment, which is read as it is laid out and not as it is composed. */
@Composable
private fun Cover(pack: PackView, tall: Dp, width: () -> Dp, picked: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val light by animateFloatAsState(if (picked || hovered) 0f else 0.28f, Motion.tap.of())
    val card = NxShapes.card
    Box(
        Modifier
            .layout { measurable, _ ->
                val placeable = measurable.measure(Constraints.fixed(width().roundToPx(), tall.roundToPx()))
                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
            }
            .graphicsLayer { shadowElevation = if (picked) 18.dp.toPx() else 0f; shape = card; clip = true }
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
    ) {
        if (pack.bannerUrl == null) NameCover(coverSeed(pack), pack.name, tall) else Picture(pack.bannerUrl, Modifier.fillMaxSize()) { NameCover(coverSeed(pack), pack.name, tall) }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = light)))
        if (!picked) {
            if (pack.bannerUrl != null) {
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.6f to Color.Transparent, 1f to NxMedia.scrim.copy(alpha = 0.85f))))
                val foot = Modifier.align(Alignment.BottomStart).padding(12.dp)
                val icon = @Composable { if (pack.iconUrl != null) Picture(pack.iconUrl, pack.name, Modifier.size(34.dp).clip(NxShapes.mark)) }
                val name = @Composable {
                    NxText(pack.name, fontFamily = familyForText(pack.name), fontSize = 17.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = NxMedia.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                // A slim cover has no room for a word beside the icon, and a low one none for a name under it.
                when {
                    tall >= NAME_BESIDE_ICON -> Row(foot, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { icon(); name() }
                    tall >= NAME_UNDER_ICON || pack.iconUrl == null -> Column(foot, verticalArrangement = Arrangement.spacedBy(8.dp)) { icon(); name() }
                    else -> Box(foot) { icon() }
                }
            }
        }
    }
}

/** From how tall a cover on its name stands beside the pack's icon, and from how tall under it. */
private val NAME_BESIDE_ICON = 260.dp
private val NAME_UNDER_ICON = 160.dp

/** How wide a cover is that is not picked, of its height. */
private const val SLIM = 0.68f

private val CoverGap = 16.dp

/** How many packs the shelf holds. All of them are in the grid under it. */
private const val SHELF = 12
