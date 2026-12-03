package dev.hivens.pixel.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import dev.hivens.look.cursor.api.CursorRole
import dev.hivens.look.cursor.api.cursor
import dev.hivens.look.sound.api.SoundRole
import dev.hivens.pixelart.PixelGrid
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * A pack as a book prints it: a framed little picture of its world in its [tint], its [name], a line on what it is,
 * the game it runs on, and a small link labelled [pick] that does [onPick]. [index] keeps each picture its own.
 */
@Composable
fun PackEntry(name: String, line: String, game: String, tint: Color, index: Int, scale: Int, pick: String, onPick: () -> Unit, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    fun dp(art: Int): Dp = with(density) { (art * scale).toDp() }
    Row(modifier) {
        Canvas(Modifier.size(dp(PICTURE_W + 2), dp(PICTURE_H + 2))) { picture(tint, index, scale) }
        Column(Modifier.padding(start = dp(5))) {
            BasicText(name, style = TextStyle(fontFamily = titleFace(), fontSize = density.px(3.5f * scale), color = INK))
            BasicText(line, style = TextStyle(fontFamily = bodyFace(), fontSize = density.px(3.5f * scale), color = INK_SOFT), modifier = Modifier.padding(top = dp(2)))
            BasicText(game, style = TextStyle(fontFamily = bodyFace(), fontSize = density.px(3f * scale), color = INK_GAME), modifier = Modifier.padding(top = dp(1)))
            var hovered by remember { mutableStateOf(false) }
            var down by remember { mutableStateOf(false) }
            HoverSound(hovered)
            val press by soundOf(SoundRole.Press)
            Box(
                Modifier
                    .padding(top = dp(2))
                    .cursor(CursorRole.Pressable)
                    .pointerInput(onPick) {
                        awaitPointerEventScope {
                            while (true) {
                                val e = awaitPointerEvent()
                                when (e.type) {
                                    PointerEventType.Enter -> hovered = true
                                    PointerEventType.Exit -> { hovered = false; down = false }
                                    PointerEventType.Press -> { down = true; e.changes.forEach { it.consume() } }
                                    PointerEventType.Release -> {
                                        if (down) {
                                            press(0f)
                                            onPick()
                                        }
                                        down = false
                                        e.changes.forEach { it.consume() }
                                    }
                                }
                            }
                        }
                    },
            ) {
                BasicText(
                    if (down) "› $pick ‹" else if (hovered) "» $pick «" else pick,
                    style = TextStyle(fontFamily = bodyFace(), fontSize = density.px(3.5f * scale), color = if (hovered) INK_LINK_HOT else INK_LINK),
                )
            }
        }
    }
}

/** A little landscape in a wooden frame: a sky lightening to the horizon, rolling ground of [tint] in blocks. */
private fun DrawScope.picture(tint: Color, index: Int, scale: Int) {
    fun px(x: Int, y: Int, c: Color, a: Float = 1f) =
        drawRect(c, Offset((x * scale).toFloat(), (y * scale).toFloat()), Size(scale.toFloat(), scale.toFloat()), a)
    for (y in 0 until PICTURE_H) for (x in 0 until PICTURE_W) {
        val ground = 17 + (sin((x + index * 5) / 5.0) * 2).roundToInt()
        val c = if (y < ground) lerp(SKY_TOP, SKY_LOW, y / ground.toFloat())
        else lerp(tint, Color.Black, if (((x / 3) + (y / 3) + index) % 4 == 0) 0.2f else 0.05f)
        px(x + 1, y + 1, if (y == ground) lerp(tint, Color.White, 0.25f) else c)
        if (y < ground - 6 && PixelGrid.bayer(x, y) > 0.97f) px(x + 1, y + 1, Color.White, 0.6f)
    }
    for (x in 0..PICTURE_W + 1) { px(x, 0, FRAME); px(x, PICTURE_H + 1, FRAME_DARK) }
    for (y in 0..PICTURE_H + 1) { px(0, y, FRAME); px(PICTURE_W + 1, y, FRAME_DARK) }
}

private const val PICTURE_W = 30
private const val PICTURE_H = 24
private val INK = Color(0xFF3A261E)
private val INK_SOFT = Color(0xFF684E40)
private val INK_GAME = Color(0xFF966838)
private val INK_LINK = Color(0xFF2E5C8A)
private val INK_LINK_HOT = Color(0xFFB0402C)
private val SKY_TOP = Color(0xFF6E9AD6)
private val SKY_LOW = Color(0xFFBCD6F0)
private val FRAME = Color(0xFF7A5A3C)
private val FRAME_DARK = Color(0xFF4A3424)
