package dev.hivens.pack.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.size.Precision
import dev.hivens.i18n.api.strings
import dev.hivens.packs.api.PackOrigin
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.press.clickable
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxMedia
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.familyForText

// What a pack is staged with, on the home and on its own page: its colours behind, its launch as the largest control,
// and what is known of it as a row of facts.

/** How much of the ink a control that is second, or cannot be pressed, is filled with. */
private const val RESTING = 0.13f

/** The side margin of what stands on a stage and of the bands under it, where there is room for one. */
val StageEdge = 40.dp
private val NarrowEdge = 16.dp

/** Under this width of the page its margins are narrow, as on a phone held upright, where a launch needs the room for its words. */
private val NARROW = 480.dp

/** The side margin of a page [width] wide: [StageEdge], or a narrow one. */
fun stageEdge(width: Dp): Dp = if (width < NARROW) NarrowEdge else StageEdge

/** Whether [BigLaunch] has a line of its own on a page [width] wide: beside the squares, on a phone held upright, it would have no room for its words. */
fun launchAlone(width: Dp): Boolean = width < 420.dp

/** How tall a stage's controls are where there is room, and where there is not. */
val StageControl = 68.dp
val StageControlSmall = 48.dp

/** The launch of a pack as the largest control on the page: a bar in the lead colour, with how far a launch is along its foot. */
@Composable
fun BigLaunch(control: LaunchControl, modifier: Modifier = Modifier, height: Dp = StageControl) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val lead = NxColor.lead()
    val fill = when {
        !control.actionable -> Brush.horizontalGradient(listOf(NxMedia.ink.copy(alpha = RESTING), NxMedia.ink.copy(alpha = RESTING)))
        else -> (if (hovered) lerp(lead, Color.White, 0.14f) else lead).let { Brush.horizontalGradient(listOf(it, lerp(it, Color.Black, 0.18f))) }
    }
    val ink = if (control.actionable) NxColor.on(lead) else NxMedia.ink.copy(alpha = 0.78f)
    val large = height >= StageControl
    Box(
        modifier.height(height).widthIn(min = if (large) 260.dp else 120.dp).clip(NxShapes.control)
            .background(fill)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, enabled = control.actionable, onClick = control.onClick),
    ) {
        Row(
            Modifier.align(Alignment.CenterStart).padding(horizontal = if (large) 24.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (large) 16.dp else 10.dp),
        ) {
            Symbol(control.icon, contentDescription = null, tint = ink, size = if (large) 30.dp else 22.dp, fill = 1f)
            NxText(control.label, fontSize = if (large) 22.sp else 16.sp, fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        // In a box of the control's size: measured beside the words, a share of the whole row's width widened the control to it.
        control.progress?.let {
            Box(Modifier.matchParentSize(), contentAlignment = Alignment.BottomStart) {
                Box(Modifier.fillMaxWidth(it.coerceIn(0f, 1f)).height(5.dp).background(ink.copy(alpha = 0.9f)))
            }
        }
    }
}

/** A square control beside [BigLaunch], for what is second to it. */
@Composable
fun SquareAction(icon: IconKey, name: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = StageControl) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Box(
        modifier.size(size).clip(NxShapes.control).background(NxMedia.ink.copy(alpha = if (hovered) 0.24f else RESTING))
            .hoverable(interaction).clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Symbol(icon, contentDescription = name, tint = NxMedia.ink, size = if (size >= StageControl) 28.dp else 22.dp) }
}

/** A small heading in capitals over its value. */
@Composable
fun Fact(label: String, value: String, small: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(if (small) 2.dp else 4.dp)) {
        NxText(label.uppercase(), fontSize = if (small) 11.sp else 13.sp, letterSpacing = if (small) 0.8.sp else 1.2.sp, fontWeight = FontWeight.SemiBold, color = NxMedia.quiet, maxLines = 1)
        NxText(value, fontSize = if (small) 17.sp else 21.sp, fontWeight = FontWeight.Medium, color = NxMedia.ink, maxLines = 1)
    }
}

/** What is known of a pack, the most asked first, each only where there is something to say. Laid out by the row it is called in. */
@Composable
fun PackFacts(
    lastPlayedEpochSecond: Long,
    playtimeSeconds: Long,
    gameVersion: String?,
    loader: String?,
    loaderVersion: String?,
    packVersion: String?,
    origin: PackOrigin? = null,
    small: Boolean = false,
) {
    val s = strings(PackUiKitModule.ID)
    Fact(s.text("packFactLastSession"), lastPlayedLabel(lastPlayedEpochSecond), small)
    playtimeLabel(playtimeSeconds)?.let { Fact(s.text("packFactPlaytime"), it, small) }
    gameVersion?.takeIf { it.isNotBlank() }?.let { Fact("Minecraft", it, small) }
    loader?.takeIf { it.isNotBlank() && !it.equals("vanilla", ignoreCase = true) }?.let {
        Fact(s.text("packFactLoader"), listOfNotNull(loaderLabel(it), loaderVersion?.takeIf(String::isNotBlank)).joinToString(" "), small)
    }
    packVersion?.let { Fact(s.text("packFactBuild"), it, small) }
    origin?.let { Fact(s.text("packFactSource"), sourceName(it), small) }
}

/** The cover of a pack nobody drew one for: its name, set as one, on its [CoverGround]. [tall] is the height it is drawn at. */
@Composable
fun NameCover(seed: String, name: String, tall: Dp) {
    CoverGround(seed, contentAlignment = Alignment.Center) {
        NxText(
            name.uppercase(),
            Modifier.padding(18.dp),
            fontFamily = familyForText(name),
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

/** The two colours of a pack nobody drew a cover for, by its [coverSeed]. On its own where the page writes the name over the cover itself. */
@Composable
fun CoverGround(seed: String, contentAlignment: Alignment = Alignment.TopStart, content: @Composable BoxScope.() -> Unit = {}) {
    val (a, b) = decorativePair(seed)
    Box(
        Modifier.fillMaxSize().background(Brush.linearGradient(listOf(lerp(a, Color.Black, 0.25f), lerp(b, Color.Black, 0.6f)))),
        contentAlignment = contentAlignment,
        content = content,
    )
}

/**
 * The colours a pack is staged on: its banner's, or the two of its own, by its [coverSeed], where it has none.
 * [alignment] says which part of the banner a place much wider than it takes.
 */
@Composable
fun PackColours(seed: String, bannerUrl: String?, modifier: Modifier = Modifier, alignment: Alignment = Alignment.Center) {
    val (a, b) = decorativePair(seed)
    Box(modifier.clipToBounds().background(Brush.linearGradient(listOf(a, b)))) {
        // Drawn past the edges: a frame around a banner would stand as two bars of its colour at the sides of the page.
        bannerUrl?.let { ColoursOf(it, alignment, Modifier.fillMaxSize().graphicsLayer { scaleX = 1.24f; scaleY = 1.24f }) }
    }
}

/**
 * The colours of [picture] without the picture: asked for a few dozen pixels wide and drawn over the whole place, so what
 * is left is where it was bright and of what colour.
 */
@Composable
private fun ColoursOf(picture: String, alignment: Alignment, modifier: Modifier) {
    val context = LocalPlatformContext.current
    val small = remember(picture, context) { ImageRequest.Builder(context).data(picture).size(36, 20).precision(Precision.EXACT).memoryCacheKey("colours:$picture").build() }
    AsyncImage(small, contentDescription = null, alignment = alignment, contentScale = ContentScale.Crop, filterQuality = FilterQuality.High, colorFilter = Vivid, modifier = modifier)
}

/** Averaged down to a few pixels a picture goes grey, so its colours are brought back up. */
private val Vivid = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.6f); timesAssign(ColorMatrix().apply { setToScale(1.4f, 1.4f, 1.4f, 1f) }) })
