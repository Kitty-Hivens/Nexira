package dev.hivens.home.page

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.hivens.pack.ui.kit.StageEdge
import dev.hivens.pack.ui.kit.stageEdge
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.nx.NxIconButton
import dev.hivens.ui.nx.NxPlayMark
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.press.clickable
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.familyForText
import dev.hivens.widget.api.LocalViewportExtent
import kotlinx.coroutines.launch

/**
 * The ceiling of what is as tall as what it says. The page scrolls, and a widget that names no ceiling is held to one
 * window of it there, which on a phone held sideways is less than a card.
 */
internal const val AS_TALL_AS_IT_IS = 40_000

/** Under this height of what the page shows at once, the home is laid out small. */
private val LOW_SCREEN = 480.dp

/** Whether the page shows little of itself at once, as on a phone held sideways. */
@Composable
internal fun lowScreen(): Boolean = LocalViewportExtent.current.height.let { it.isSpecified && it < LOW_SCREEN }

/** The heading of a band: large, with how many there are and the arrows of its [shelf] at the far end. [ink] is for one over a picture. */
@Composable
internal fun BandTitle(text: String, count: Int? = null, shelf: ScrollableState? = null, ink: Color = NxInk.main, edge: Dp = StageEdge) {
    val scope = rememberCoroutineScope()
    Row(Modifier.fillMaxWidth().padding(horizontal = edge), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        NxText(text, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = ink)
        if (count != null) NxText(count.toString(), fontSize = 18.sp, color = NxInk.quiet)
        Box(Modifier.weight(1f))
        if (shelf != null && (shelf.canScrollForward || shelf.canScrollBackward)) {
            NxIconButton(NxIcon.ChevronLeft, tint = ink, modifier = Modifier.size(44.dp), contentDescription = null, enabled = shelf.canScrollBackward, onClick = { scope.launch { shelf.turnBack() } })
            NxIconButton(NxIcon.ChevronRight, tint = ink, modifier = Modifier.size(44.dp), contentDescription = null, enabled = shelf.canScrollForward, onClick = { scope.launch { shelf.turnOn() } })
        }
    }
}

/**
 * A band of the home: its heading over a shelf that scrolls sideways out of the window. [first] is what the shelf starts
 * with: when something comes in before it, the shelf shows that, unless somebody has scrolled it already. Left to itself
 * a list holds on to what it showed first and hides what came. [content] is told how wide a card may be to be seen whole.
 */
@Composable
internal fun Band(title: String, count: Int? = null, first: Any? = null, gap: Dp = 20.dp, content: LazyListScope.(Dp) -> Unit) {
    val shelf = rememberLazyListState()
    var moved by remember { mutableStateOf(false) }
    LaunchedEffect(shelf.isScrollInProgress) { if (shelf.isScrollInProgress) moved = true }
    LaunchedEffect(first) { if (!moved) shelf.requestScrollToItem(0) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val edge = stageEdge(maxWidth)
        val whole = maxWidth - edge * 2
        Column(Modifier.padding(top = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // Beside a heading the arrows have no room on a phone held upright, where a finger moves the shelf.
            BandTitle(title, count, shelf.takeIf { whole >= 400.dp }, edge = edge)
            LazyRow(Modifier.draggedByMouse(shelf), state = shelf, contentPadding = PaddingValues(horizontal = edge), horizontalArrangement = Arrangement.spacedBy(gap)) { content(whole) }
        }
    }
}

/**
 * A card in two tones: who it is about on the darker one, and what is said of it on the lighter one under it. At most
 * [whole] wide. One with a [start] is pressed for that, and has the sign of it.
 */
@Composable
internal fun TwoToneCard(
    name: String,
    whole: Dp,
    onClick: () -> Unit,
    start: CardStart? = null,
    picture: @Composable BoxScope.() -> Unit,
    said: @Composable RowScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val pressed = if (start == null) onClick else start.onClick
    val lit = hovered && pressed != null
    val up = if (lit) 0.05f else 0f
    Column(
        Modifier.width(minOf(380.dp, whole)).clip(NxShapes.card).hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, enabled = pressed != null, onClickLabel = start?.label) { pressed?.invoke() },
    ) {
        Row(
            Modifier.fillMaxWidth().height(88.dp).background(NxColor.wash(NxInk.main, 0.09f + up)).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(Modifier.size(60.dp).clip(NxShapes.mark).background(NxColor.wash(NxInk.main, 0.16f)), contentAlignment = Alignment.Center, content = picture)
            NxText(name, Modifier.weight(1f), fontFamily = familyForText(name), fontSize = 20.sp, color = NxInk.main, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (start != null) NxPlayMark(start.mark, lit, start.label)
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
internal fun PictureCard(picture: String?, title: String, whole: Dp, text: String?, foot: String, onClick: (() -> Unit)?, stand: @Composable () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Column(
        Modifier.width(minOf(if (lowScreen()) 290.dp else 400.dp, whole)).clip(NxShapes.card).hoverable(interaction)
            .then(if (onClick == null) Modifier else Modifier.clickable(interactionSource = interaction, indication = null, onClick = onClick)),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(NxColor.wash(NxInk.main, 0.16f))) {
            if (picture == null) stand() else AsyncImage(picture, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Column(Modifier.fillMaxWidth().height(148.dp).background(NxColor.wash(NxInk.main, if (hovered && onClick != null) 0.16f else 0.11f)).padding(16.dp)) {
            NxText(title, fontFamily = familyForText(title), fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, color = NxInk.main, maxLines = if (text == null) 3 else 1, overflow = TextOverflow.Ellipsis)
            Box(Modifier.weight(1f).padding(top = 6.dp)) {
                if (text != null) NxText(text, fontFamily = familyForText(text), fontSize = 15.sp, lineHeight = 20.sp, color = NxInk.quiet, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            NxText(foot, fontSize = 14.sp, color = NxInk.quiet, maxLines = 1)
        }
    }
}
