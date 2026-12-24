package dev.hivens.accounts.nx

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.ui.nx.NxText
import dev.hivens.raster.api.Rasters
import dev.hivens.raster.image.toImageBitmap
import dev.hivens.ui.skin3d.Cycles
import dev.hivens.ui.skin3d.PoseSource
import dev.hivens.ui.skin3d.Poses
import dev.hivens.ui.skin3d.SkinFraming
import dev.hivens.ui.skin3d.SkinView3D
import dev.hivens.ui.skin3d.SkinViewState
import dev.hivens.ui.skin3d.asSource
import dev.hivens.ui.skin3d.layered
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxMedia
import dev.hivens.ui.theme.familyForText
import dev.hivens.wardrobe.api.PlayerRef
import dev.hivens.wardrobe.api.PlayerSkinView
import dev.hivens.wardrobe.api.WardrobeKeys
import java.io.File
import kotlin.math.cbrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What the figure on the stage does. */
internal enum class Posing(val source: () -> PoseSource) {
    Stand({ Cycles.idle() }),
    Greet({ layered(Poses.Wave.asSource(), Cycles.handWave()) }),

    /** Hands over the eyes, while a password is typed. */
    LookAway({ Poses.FaceCover.asSource() }),
}

/**
 * [player] as a figure on the colours of their own skin, with [title] large beside it and [label] in capitals over that. On a
 * stage taller than it is wide the figure takes the width, and the two are written over its foot.
 * With no player it is one of the game's own skins, and only the colours where not even those are known.
 */
@Composable
internal fun PlayerStage(player: PlayerRef?, label: String?, title: String, posing: Posing, modifier: Modifier, corner: @Composable BoxScope.() -> Unit = {}) {
    val skin = skinOf(player)
    BoxWithConstraints(modifier.clipToBounds()) {
        val upright = maxHeight > maxWidth
        val figure = minOf(maxWidth, maxHeight)
        Crossfade(skin, Modifier.fillMaxSize(), animationSpec = Motion.pageSwap.of(), label = "player") { shown ->
            Box(Modifier.fillMaxSize()) {
                Ground(shown)
                if (shown != null) Figure(shown, posing, Modifier.align(Alignment.BottomEnd).width(figure).fillMaxHeight())
            }
        }
        val shade = if (upright) Brush.verticalGradient(0.5f to Color.Transparent, 1f to NxMedia.scrim.copy(alpha = 0.62f)) else Brush.horizontalGradient(0f to NxMedia.scrim.copy(alpha = 0.42f), 0.7f to Color.Transparent)
        Box(Modifier.fillMaxSize().background(shade))
        Column(Modifier.align(Alignment.BottomStart).padding(start = CARD_EDGE, bottom = 20.dp).widthIn(max = 270.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (label != null) NxText(
                label.uppercase(), fontSize = 13.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.SemiBold, color = NxMedia.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            val long = title.length > 11
            NxText(
                title, fontFamily = familyForText(title), fontSize = if (long) 24.sp else 32.sp, lineHeight = if (long) 29.sp else 38.sp, fontWeight = FontWeight.Bold,
                color = NxMedia.ink, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        corner()
    }
}

/** The colours of [skin], or the lead colour's where there is none, darkened enough to be written on. */
@Composable
private fun Ground(skin: ImageBitmap?) {
    val lead = NxColor.lead()
    val (near, far) = remember(skin, lead) { skin?.let(::coloursOf) ?: (lerp(lead, Color.Black, 0.25f) to lerp(lead, Color.Black, 0.6f)) }
    val card = NxColor.wash(NxMedia.scrim, 0f)
    val shade = if (card.luminance() < 0.5f) arrayOf(0f to NxMedia.scrim.copy(alpha = 0.1f), 0.6f to NxMedia.scrim.copy(alpha = 0.2f), 1f to card)
    else arrayOf(0f to NxMedia.scrim.copy(alpha = 0.1f), 1f to NxMedia.scrim.copy(alpha = 0.5f))
    Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(far, near))).background(Brush.verticalGradient(*shade)))
}

@Composable
private fun Figure(skin: ImageBitmap, posing: Posing, modifier: Modifier) {
    val state = remember { SkinViewState(initialYaw = -0.42f, initialPitch = 0.06f, initialAnimation = posing.source()) }
    LaunchedEffect(posing) { state.play(posing.source()) }
    SkinView3D(skin, rim = NxColor.lead(), moves = Motion.drift != null, modifier, autoSpin = false, framing = SkinFraming.Bust, state = state)
}

/** The skin the wardrobe has of [player], a standard one for a player without one, and null until either is known. */
@Composable
private fun skinOf(player: PlayerRef?): ImageBitmap? {
    val own = rememberScopedSource(WardrobeKeys.Players).valueOrNull()?.get(player?.key)
    val standard = rememberScopedSource(WardrobeKeys.Wardrobe).valueOrNull()?.standard?.firstOrNull()?.texture
    val file = own?.texture ?: standard.takeIf { player == null || own?.status == PlayerSkinView.Status.None }
    val picture by produceState<ImageBitmap?>(null, file, own?.revision) {
        value = file?.let { withContext(Dispatchers.IO) { runCatching { Rasters.found?.decode(File(it).readBytes())?.toImageBitmap() }.getOrNull() } }
    }
    return picture
}

/** The colour a skin is dressed in and the one of its head, as bright as a stage takes them. */
internal fun coloursOf(skin: ImageBitmap): Pair<Color, Color> {
    val cell = (skin.width / 64).coerceAtLeast(1)
    val pixels = skin.toPixelMap()
    fun mean(left: Int, top: Int, width: Int, height: Int): Color {
        var red = 0f; var green = 0f; var blue = 0f; var weight = 0f
        for (y in top until top + height) for (x in left until left + width) {
            if (x * cell >= skin.width || y * cell >= skin.height) continue
            val c = pixels[x * cell, y * cell]
            // The strong colours count for more, or a shirt with a grey seam turns the whole stage grey.
            val w = c.alpha * (0.15f + maxOf(c.red, c.green, c.blue) - minOf(c.red, c.green, c.blue))
            red += c.red * w; green += c.green * w; blue += c.blue * w; weight += w
        }
        return if (weight == 0f) Color.DarkGray else Color(red / weight, green / weight, blue / weight)
    }
    return staged(mean(20, 20, 8, 12), 0.34f) to staged(mean(8, 0, 8, 8), 0.16f)
}

/** [colour] brought to the brightness [light], so that a black skin still has a stage and a white one does not glare. */
internal fun staged(colour: Color, light: Float): Color {
    val now = colour.luminance()
    return if (now > light) lerp(colour, Color.Black, (1f - light / now) * 0.6f) else lerp(colour, Color.White, (cbrt(light) - cbrt(now)) * 0.6f)
}
