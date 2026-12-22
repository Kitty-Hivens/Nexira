package dev.hivens.home.page

import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.size.Precision
import dev.hivens.pack.ui.kit.LaunchControl
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.nx.NxIconButton
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.press.clickable
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxMedia
import dev.hivens.ui.theme.familyForText
import kotlinx.coroutines.launch

/** The side margin every band of the home keeps, which its shelves scroll out through. */
internal val HOME_EDGE = 40.dp

/** Corners of the home's plates: nearly square, so a row of them reads as one band. */
internal val PlateShape = RoundedCornerShape(4.dp)

/** The heading of a band: large, with how many there are and the arrows of its shelf at the far end. */
@Composable
internal fun BandTitle(text: String, count: Int? = null, shelf: LazyListState? = null) {
    val scope = rememberCoroutineScope()
    Row(Modifier.fillMaxWidth().padding(horizontal = HOME_EDGE), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        NxText(text, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = NxInk.main)
        if (count != null) NxText(count.toString(), fontSize = 18.sp, color = NxInk.quiet)
        Box(Modifier.weight(1f))
        if (shelf != null && (shelf.canScrollForward || shelf.canScrollBackward)) {
            NxIconButton(NxIcon.ChevronLeft, modifier = Modifier.size(44.dp), contentDescription = null, enabled = shelf.canScrollBackward, onClick = { scope.launch { shelf.animateScrollToItem((shelf.firstVisibleItemIndex - 3).coerceAtLeast(0)) } })
            NxIconButton(NxIcon.ChevronRight, modifier = Modifier.size(44.dp), contentDescription = null, enabled = shelf.canScrollForward, onClick = { scope.launch { shelf.animateScrollToItem(shelf.firstVisibleItemIndex + 3) } })
        }
    }
}

/**
 * A band of the home: its heading over a shelf that scrolls sideways out of the window. [first] is what the shelf starts
 * with: when something comes in before it, the shelf shows that, unless somebody has scrolled it already. Left to itself
 * a list holds on to what it showed first and hides what came.
 */
@Composable
internal fun Band(title: String, count: Int? = null, first: Any? = null, gap: Dp = 20.dp, content: LazyListScope.() -> Unit) {
    val shelf = rememberLazyListState()
    var moved by remember { mutableStateOf(false) }
    LaunchedEffect(shelf.isScrollInProgress) { if (shelf.isScrollInProgress) moved = true }
    LaunchedEffect(first) { if (!moved) shelf.requestScrollToItem(0) }
    Column(Modifier.padding(top = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        BandTitle(title, count, shelf)
        LazyRow(state = shelf, contentPadding = PaddingValues(horizontal = HOME_EDGE), horizontalArrangement = Arrangement.spacedBy(gap), content = content)
    }
}

/** A small heading in capitals over its value, as the facts of a pack stand in a row. */
@Composable
internal fun Fact(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        NxText(label.uppercase(), fontSize = 13.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.SemiBold, color = NxMedia.quiet, maxLines = 1)
        NxText(value, fontSize = 21.sp, fontWeight = FontWeight.Medium, color = NxMedia.ink, maxLines = 1)
    }
}

/** The launch of a pack as the largest control on the page: a bar in the lead colour, with how far a launch is along its foot. */
@Composable
internal fun BigLaunch(control: LaunchControl) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val fill = if (control.actionable) NxColor.lead() else Color(0xFF3A3F47)
    val lit = if (hovered && control.actionable) lerp(fill, Color.White, 0.14f) else fill
    val ink = NxColor.on(fill)
    Box(
        Modifier.height(68.dp).widthIn(min = 260.dp).clip(PlateShape)
            .background(Brush.horizontalGradient(listOf(lit, lerp(lit, Color.Black, 0.18f))))
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, enabled = control.actionable, onClick = control.onClick),
    ) {
        Row(Modifier.align(Alignment.CenterStart).padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Symbol(control.icon, contentDescription = null, tint = ink, size = 30.dp, fill = 1f)
            NxText(control.label, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1)
        }
        control.progress?.let { Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(it.coerceIn(0f, 1f)).height(5.dp).background(ink.copy(alpha = 0.9f))) }
    }
}

/** A square control beside [BigLaunch], for what is second to it. */
@Composable
internal fun SquareAction(icon: IconKey, name: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Box(
        Modifier.size(68.dp).clip(PlateShape).background(NxMedia.ink.copy(alpha = if (hovered) 0.24f else 0.13f))
            .hoverable(interaction).clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Symbol(icon, contentDescription = name, tint = NxMedia.ink, size = 28.dp) }
}

/**
 * A card in two tones: who it is about on the darker one, and what is said of it on the lighter one under it.
 */
@Composable
internal fun TwoToneCard(name: String, onClick: () -> Unit, picture: @Composable BoxScope.() -> Unit, said: @Composable RowScope.() -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val up = if (hovered) 0.05f else 0f
    Column(Modifier.width(380.dp).clip(PlateShape).hoverable(interaction).clickable(interactionSource = interaction, indication = null, onClick = onClick)) {
        Row(
            Modifier.fillMaxWidth().height(88.dp).background(NxColor.wash(NxInk.main, 0.09f + up)).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(Modifier.size(60.dp).clip(PlateShape).background(NxColor.wash(NxInk.main, 0.16f)), contentAlignment = Alignment.Center, content = picture)
            NxText(name, fontFamily = familyForText(name), fontSize = 20.sp, color = NxInk.main, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(
            Modifier.fillMaxWidth().height(46.dp).background(NxColor.wash(NxInk.main, 0.15f + up)).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            content = said,
        )
    }
}

@Composable
internal fun RowScope.Strong(text: String) = NxText(text, fontSize = 15.sp, color = NxInk.main, maxLines = 1)

@Composable
internal fun RowScope.Quiet(text: String) = NxText(text, Modifier.weight(1f), fontSize = 15.sp, color = NxInk.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)

/** A card with its picture on top and what it says on a plate under it. [stand] is in the place of a picture there is none of. */
@Composable
internal fun PictureCard(picture: String?, title: String, text: String?, foot: String, onClick: (() -> Unit)?, stand: @Composable () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Column(
        Modifier.width(400.dp).clip(PlateShape).hoverable(interaction)
            .then(if (onClick == null) Modifier else Modifier.clickable(interactionSource = interaction, indication = null, onClick = onClick)),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(NxColor.wash(NxInk.main, 0.16f))) {
            if (picture == null) stand() else AsyncImage(picture, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Column(Modifier.fillMaxWidth().height(148.dp).background(NxColor.wash(NxInk.main, if (hovered && onClick != null) 0.16f else 0.11f)).padding(16.dp)) {
            NxText(title, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, color = NxInk.main, maxLines = if (text == null) 3 else 1, overflow = TextOverflow.Ellipsis)
            Box(Modifier.weight(1f).padding(top = 6.dp)) {
                if (text != null) NxText(text, fontSize = 15.sp, lineHeight = 20.sp, color = NxInk.quiet, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            NxText(foot, fontSize = 14.sp, color = NxInk.quiet, maxLines = 1)
        }
    }
}

/**
 * The colours of [picture] without the picture: asked for a few dozen pixels wide and drawn over the whole place, so what
 * is left is where it was bright and of what colour.
 */
@Composable
internal fun ColoursOf(picture: String, modifier: Modifier) {
    val context = LocalPlatformContext.current
    val small = remember(picture, context) { ImageRequest.Builder(context).data(picture).size(36, 20).precision(Precision.EXACT).memoryCacheKey("colours:$picture").build() }
    AsyncImage(small, contentDescription = null, contentScale = ContentScale.Crop, filterQuality = FilterQuality.High, colorFilter = Vivid, modifier = modifier)
}

/** Averaged down to a few pixels a picture goes grey, so its colours are brought back up. */
private val Vivid = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.9f); timesAssign(ColorMatrix().apply { setToScale(1.5f, 1.5f, 1.5f, 1f) }) })
