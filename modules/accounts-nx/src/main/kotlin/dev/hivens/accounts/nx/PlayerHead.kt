package dev.hivens.accounts.nx

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import dev.hivens.raster.api.Raster
import dev.hivens.raster.api.Rasters
import dev.hivens.raster.api.toArgb
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxShapes
import dev.hivens.wardrobe.api.AskPlayer
import dev.hivens.wardrobe.api.PlayerRef
import dev.hivens.wardrobe.api.WardrobeKeys
import java.nio.file.Paths
import kotlin.io.path.readBytes
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Asks the wardrobe for the skin of each of [players], once for as long as this is composed. */
@Composable
fun AskForSkins(players: List<PlayerRef>) {
    val ask = rememberScopedCommand(WardrobeKeys.AskPlayer) ?: return
    val asked = remember { HashSet<String>() }
    LaunchedEffect(players, ask) { players.forEach { if (asked.add(it.key)) ask(AskPlayer(it)) } }
}

/**
 * The face of [player] with their hat on, off the skin the wardrobe keeps, or the sign of a person until one is known.
 * It asks for none, see [AskForSkins].
 */
@Composable
fun PlayerHead(player: PlayerRef?, size: Dp, modifier: Modifier = Modifier) {
    val face = player?.let { key(it.key) { faceOf(it) } }
    Box(modifier.size(size).clip(NxShapes.mark).background(NxColor.wash(NxInk.quiet, 0.16f)), contentAlignment = Alignment.Center) {
        if (face == null) {
            Symbol(NxIcon.Person, contentDescription = null, tint = NxInk.quiet, size = size * 0.62f)
        } else {
            Canvas(Modifier.fillMaxSize()) {
                // Each edge is rounded once, so two cells share it and no seam shows between them.
                fun edge(cell: Int, side: Float) = (cell * side / FACE).roundToInt().toFloat()
                for (row in 0 until FACE) for (column in 0 until FACE) {
                    val from = Offset(edge(column, this.size.width), edge(row, this.size.height))
                    val to = Offset(edge(column + 1, this.size.width), edge(row + 1, this.size.height))
                    drawRect(Color(face[row * FACE + column]), from, Size(to.x - from.x, to.y - from.y))
                }
            }
        }
    }
}

@Composable
private fun faceOf(player: PlayerRef): IntArray? {
    val skin = rememberScopedSource(WardrobeKeys.Players).valueOrNull()?.get(player.key)
    val face by produceState<IntArray?>(null, skin?.texture, skin?.revision) {
        val texture = skin?.texture
        value = if (texture == null) null else withContext(Dispatchers.IO) {
            runCatching { Rasters.found?.decode(Paths.get(texture).readBytes())?.let(::faceIn) }.getOrNull()
        }
    }
    return face
}

/** How many pixels a side of the face has in a skin of the ordinary size. */
internal const val FACE = 8

/**
 * The front of the head in [skin] as [FACE] by [FACE] opaque colours, row by row, with the hat laid over it. Null for a
 * picture that is no skin. A skin of a larger size is read at the middle of each cell.
 */
internal fun faceIn(skin: Raster): IntArray? {
    val cell = skin.width / 64
    if (cell < 1 || skin.height < 32 * cell) return null
    val pixels = skin.toArgb()
    fun at(x: Int, y: Int) = pixels[(y * cell + cell / 2) * skin.width + x * cell + cell / 2]
    // The oldest skins have no transparency, and what fills the hat's place there is no hat.
    val hatted = skin.height > skin.width / 2 || (0 until FACE * FACE).any { at(40 + it % FACE, 8 + it / FACE) ushr 24 == 0 }
    return IntArray(FACE * FACE) { i ->
        val x = i % FACE
        val y = 8 + i / FACE
        val face = at(8 + x, y) or OPAQUE
        if (hatted) over(at(40 + x, y), face) else face
    }
}

private fun over(top: Int, bottom: Int): Int {
    val alpha = top ushr 24
    fun channel(shift: Int): Int {
        val a = (top ushr shift) and 0xFF
        val b = (bottom ushr shift) and 0xFF
        return ((a * alpha + b * (255 - alpha)) / 255) shl shift
    }
    return OPAQUE or channel(16) or channel(8) or channel(0)
}

private const val OPAQUE = 0xFF shl 24
