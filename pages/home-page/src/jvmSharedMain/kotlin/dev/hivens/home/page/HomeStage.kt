package dev.hivens.home.page

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.i18n.api.strings
import dev.hivens.pack.page.api.PackPage
import dev.hivens.pack.ui.kit.BigLaunch
import dev.hivens.pack.ui.kit.PackColours
import dev.hivens.pack.ui.kit.PackFacts
import dev.hivens.pack.ui.kit.PendingUpdateBadge
import dev.hivens.pack.ui.kit.SquareAction
import dev.hivens.pack.ui.kit.StageControl
import dev.hivens.pack.ui.kit.StageControlSmall
import dev.hivens.pack.ui.kit.decorativePair
import dev.hivens.pack.ui.kit.rememberLaunchControl
import dev.hivens.pack.ui.kit.rememberPackArt
import dev.hivens.packs.api.PackKeys
import dev.hivens.packs.api.PackView
import dev.hivens.pages.api.PagesKeys
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.nx.Picture
import dev.hivens.ui.press.clickable
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxMedia
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.familyForText
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance

/**
 * The packs played last on a shelf, and the one picked of them on stage: its picture stands wide among the narrow ones,
 * its colours fill the ground behind and run down into the page, and under it are its launch and its facts. The rest of
 * the home follows the pick ([HomeKeys.Picked]).
 */
@Widget(
    id = "home.stage",
    enter = "fade",
    displayName = "widget.home.stage",
    minWidth = 320, minHeight = 400,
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
        val tall = (maxWidth * 0.2f).coerceIn(190.dp, 460.dp)
        val narrow = maxWidth < 720.dp
        Crossfade(picked, Modifier.matchParentSize(), animationSpec = Motion.pageSwap.of(), label = "stage") { Ground(it) }
        Column(Modifier.padding(top = 28.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            val shelf = rememberLazyListState()
            LaunchedEffect(picked.id) { shelf.animateScrollToItem(packs.indexOf(picked).coerceAtLeast(0)) }
            BandTitle(s.text("homeStageTitle"), shelf = shelf, ink = NxMedia.ink)
            LazyRow(state = shelf, contentPadding = PaddingValues(horizontal = HOME_EDGE), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                itemsIndexed(packs, key = { _, pack -> pack.id }) { _, pack ->
                    val here = pack.id == picked.id
                    Cover(pack, tall, here) { if (here) show(PackPage.show(pack.id)) else pick(pack.id) }
                }
            }
            Column(Modifier.padding(horizontal = HOME_EDGE), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    NxText(
                        picked.name,
                        Modifier.weight(1f, fill = false),
                        fontFamily = familyForText(picked.name),
                        fontSize = if (narrow) 26.sp else 38.sp,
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
                    val side = if (narrow) StageControlSmall else StageControl
                    Row(if (narrow) Modifier.fillMaxWidth() else Modifier, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        BigLaunch(rememberLaunchControl(picked, session), if (narrow) Modifier.weight(1f) else Modifier, side)
                        SquareAction(NxIcon.Tune, s.text("homeStageOpen"), { show(PackPage.show(picked.id)) }, size = side)
                        if (openFolder != null) SquareAction(NxIcon.FolderOpen, s.text("homeStageFolder"), { openFolder(picked.id) }, size = side)
                    }
                    PackFacts(picked.lastPlayedEpochSecond, picked.playtimeSeconds, picked.gameVersion, picked.loader, picked.loaderVersion, picked.packVersion, small = narrow)
                }
            }
        }
    }
}

/**
 * What stands behind the stage: the colours of the picked pack under a dark the words are read on. On a dark page they run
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
        PackColours(pack.id, rememberPackArt(pack).bannerUrl, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(*shade)))
    }
}

/** A pack on the shelf: narrow until it is [picked], then as wide as its picture. */
@Composable
private fun Cover(pack: PackView, tall: Dp, picked: Boolean, onClick: () -> Unit) {
    val art = rememberPackArt(pack)
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val width by animateDpAsState(if (picked) tall * 1.9f else tall * 0.68f, Motion.panelSlide.of())
    val light by animateFloatAsState(if (picked || hovered) 0f else 0.28f, Motion.tap.of())
    val card = NxShapes.card
    Box(
        Modifier.size(width, tall)
            .graphicsLayer { shadowElevation = if (picked) 18.dp.toPx() else 0f; shape = card; clip = true }
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
    ) {
        if (art.bannerUrl == null) NameCover(pack, tall) else Picture(art.bannerUrl, Modifier.fillMaxSize()) { NameCover(pack, tall) }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = light)))
        if (!picked) {
            if (art.bannerUrl != null) {
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.6f to Color.Transparent, 1f to NxMedia.scrim.copy(alpha = 0.85f))))
                Row(Modifier.align(Alignment.BottomStart).padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (art.iconUrl != null) Picture(art.iconUrl, pack.name, Modifier.size(34.dp).clip(NxShapes.mark))
                    NxText(pack.name, fontFamily = familyForText(pack.name), fontSize = 17.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = NxMedia.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** The cover of a pack nobody drew one for: its name, set as one, on its two colours. */
@Composable
internal fun NameCover(pack: PackView, tall: Dp) {
    val (a, b) = decorativePair(pack.id)
    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(lerp(a, Color.Black, 0.25f), lerp(b, Color.Black, 0.6f)))), contentAlignment = Alignment.Center) {
        NxText(
            pack.name.uppercase(),
            Modifier.padding(18.dp),
            fontFamily = familyForText(pack.name),
            fontSize = (tall.value / 13f).sp,
            lineHeight = (tall.value / 11.5f).sp,
            letterSpacing = 1.sp,
            fontWeight = FontWeight.Black,
            color = NxMedia.ink,
            textAlign = TextAlign.Center,
            maxLines = 5,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** How many packs the shelf holds. All of them are on the library's page. */
private const val SHELF = 12
