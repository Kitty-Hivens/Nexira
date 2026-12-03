package dev.hivens.pixel.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import androidx.compose.ui.unit.IntOffset
import dev.hivens.background.api.LedgeBoard
import dev.hivens.background.api.ledge
import dev.hivens.look.cursor.api.CursorRole
import dev.hivens.look.cursor.api.cursor
import dev.hivens.look.sound.api.SoundRole
import dev.hivens.pixelart.PixelGrid

/** The launcher's name in the corner, in the title face, sized to the art grid of a window [heightPx] tall. */
@Composable
fun Wordmark(heightPx: Int, modifier: Modifier = Modifier) {
    val scale = PixelGrid.scaleFor(heightPx)
    val density = LocalDensity.current
    BasicText(
        "NEXIRA",
        style = TextStyle(fontFamily = titleFace(), fontSize = density.px(6f * scale), color = WORDMARK, letterSpacing = density.px(scale.toFloat()), shadow = shadowOf(scale)),
        modifier = modifier,
    )
}

/**
 * The pack about to be played and its Play button, as a pixel panel: a dark plate with a lit top and left edge and a
 * shaded bottom and right one, the pack's [name] and [version], and an amber button labelled [play] that sinks a pixel
 * while pressed.
 * Both tops are ledges on [ledges] for the snow. Sized to the art grid of a window [heightPx] tall.
 */
@Composable
fun PackPlate(name: String, version: String, play: String, onPlay: () -> Unit, heightPx: Int, modifier: Modifier = Modifier, ledges: LedgeBoard? = null) {
    val scale = PixelGrid.scaleFor(heightPx)
    val density = LocalDensity.current
    fun art(n: Int): Dp = with(density) { (n * scale).toDp() }
    val title = titleFace()
    val body = bodyFace()
    Box(
        modifier
            .width(art(92))
            .height(art(22))
            .then(if (ledges != null) Modifier.ledge(ledges, "chrome.plate") else Modifier),
    ) {
        Canvas(Modifier.fillMaxSize()) { bevel(scale, PLATE, PLATE_LIGHT, PLATE_DARK) }
        Column(Modifier.padding(start = art(6), top = art(5))) {
            BasicText(name, style = TextStyle(fontFamily = title, fontSize = density.px(4f * scale), color = INK, shadow = shadowOf(scale)))
            BasicText(version, style = TextStyle(fontFamily = body, fontSize = density.px(4f * scale), color = INK_QUIET), modifier = Modifier.padding(top = art(2)))
        }
        var hovered by remember { mutableStateOf(false) }
        var down by remember { mutableStateOf(false) }
        HoverSound(hovered)
        val press by soundOf(SoundRole.Press)
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .offset { IntOffset(-4 * scale, if (down) scale else 0) }
                .width(art(32))
                .height(art(13))
                .then(if (ledges != null) Modifier.ledge(ledges, "chrome.play") else Modifier)
                .cursor(CursorRole.Pressable)
                .pointerInput(onPlay) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            when (event.type) {
                                PointerEventType.Enter -> hovered = true
                                PointerEventType.Exit -> { hovered = false; down = false }
                                PointerEventType.Press -> { down = true; event.changes.forEach { it.consume() } }
                                PointerEventType.Release -> {
                                    if (down) {
                                        press(0f)
                                        onPlay()
                                    }
                                    down = false
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        }
                    }
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                if (down) bevel(scale, BUTTON, BUTTON_DARK, BUTTON_LIGHT) else bevel(scale, if (hovered) BUTTON_HOT else BUTTON, BUTTON_LIGHT, BUTTON_DARK)
            }
            BasicText(
                play,
                style = TextStyle(fontFamily = title, fontSize = density.px(4f * scale), color = BUTTON_INK),
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }
}

/** A pixel panel's face: [fill], an edge of [light] along the top and left, of [dark] along the bottom and right. */
private fun DrawScope.bevel(scale: Int, fill: Color, light: Color, dark: Color) {
    val w = size.width
    val h = size.height
    val p = scale.toFloat()
    drawRect(fill)
    drawRect(light, Offset.Zero, Size(w, p))
    drawRect(light, Offset.Zero, Size(p, h))
    drawRect(dark, Offset(0f, h - p), Size(w, p))
    drawRect(dark, Offset(w - p, 0f), Size(p, h))
}

private val WORDMARK = Color(0xFFF2EEE6)
private val PLATE = Color(0xEE100C1E)
private val PLATE_LIGHT = Color(0xFF463C6E)
private val PLATE_DARK = Color(0xFF080610)
private val INK = Color(0xFFF2EEE6)
private val INK_QUIET = Color(0xFFB0AAC8)
private val BUTTON = Color(0xFFFFC46B)
private val BUTTON_HOT = Color(0xFFFFD48C)
private val BUTTON_LIGHT = Color(0xFFFFE6AA)
private val BUTTON_DARK = Color(0xFFB07028)
private val BUTTON_INK = Color(0xFF281808)
