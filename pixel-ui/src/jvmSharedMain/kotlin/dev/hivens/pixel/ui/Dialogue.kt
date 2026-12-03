package dev.hivens.pixel.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import dev.hivens.background.api.LedgeBoard
import dev.hivens.background.api.ledge
import dev.hivens.look.sound.api.SoundRole
import dev.hivens.look.cursor.api.CursorRole
import dev.hivens.look.cursor.api.cursor
import dev.hivens.pixelart.PixelGrid
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** A choice offered under the last line of a dialogue: its [label] and what [pick] does. */
class DialogueChoice(val label: String, val pick: () -> Unit)

/**
 * Someone talking to the player the way games do, in a box along the bottom of the window: each of [lines] is typed
 * out letter by letter, pausing a little at punctuation, and a blinking arrow says there is more. A press, Space or
 * Enter finishes the line being typed, or goes on to the next. Under the last line stand [choices]. The box slides up
 * into view, and its top is a ledge on [ledges]. Sized to the art grid of a window [heightPx] tall.
 */
@Composable
fun PixelDialogue(lines: List<String>, choices: List<DialogueChoice>, heightPx: Int, modifier: Modifier = Modifier, ledges: LedgeBoard? = null) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val scale = PixelGrid.scaleFor(heightPx)
        val artW = constraints.maxWidth / scale
        val artH = constraints.maxHeight / scale
        val boxW = min(DIALOGUE_WIDTH, artW - 24)
        val boxH = DIALOGUE_HEIGHT
        val boxX = (artW - boxW) / 2
        val boxY = artH - boxH - 10
        val density = LocalDensity.current
        fun dp(art: Int): Dp = with(density) { (art * scale).toDp() }

        var line by remember { mutableIntStateOf(0) }
        var typed by remember { mutableIntStateOf(0) }
        var time by remember { mutableFloatStateOf(0f) }
        val text = lines.getOrElse(line) { "" }
        val done = typed >= text.length
        val rise = remember { Animatable(1f) }
        val focus = remember { FocusRequester() }
        val opened by soundOf(SoundRole.Open)
        val letter by soundOf(SoundRole.Letter)
        val press by soundOf(SoundRole.Press)
        LaunchedEffect(Unit) {
            focus.requestFocus()
            opened(0f)
            rise.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow))
        }
        // The typing: thirty-odd letters a second, a beat longer after a comma and longer after a full stop.
        LaunchedEffect(line) {
            typed = 0
            var last = -1L
            var wait = 0f
            // The voice blips on letters, never faster than one in forty-five milliseconds, so it chatters and never buzzes.
            var lastBlip = -1f
            while (true) {
                withFrameNanos { now ->
                    val dt = if (last < 0) 0f else (now - last) / 1e9f
                    last = now
                    time += dt
                    if (typed < text.length) {
                        wait -= dt
                        if (wait <= 0f) {
                            val ch = text[typed]
                            typed++
                            if (ch.isLetterOrDigit() && time - lastBlip >= 0.045f) {
                                lastBlip = time
                                letter(0f)
                            }
                            wait = when (ch) {
                                '.', '!', '?' -> 0.28f
                                ',', ':' -> 0.12f
                                else -> 0.03f
                            }
                        }
                    }
                }
            }
        }
        fun advance() {
            when {
                !done -> typed = text.length
                line < lines.size - 1 -> {
                    press(0f)
                    line++
                }
            }
        }
        val last = line == lines.size - 1
        val lift = (rise.value * (boxH + 14)).roundToInt()
        Box(
            Modifier
                .fillMaxSize()
                .focusRequester(focus)
                .focusable()
                .onKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                    if (e.key == Key.Spacebar || e.key == Key.Enter || e.key == Key.DirectionRight) { advance(); true } else false
                },
        ) {
            Box(
                Modifier
                    .offset { IntOffset(boxX * scale, (boxY + lift) * scale) }
                    .size(dp(boxW), dp(boxH))
                    .then(if (ledges != null) Modifier.ledge(ledges, "dialogue") else Modifier)
                    .pointerInput(line, done) {
                        awaitPointerEventScope {
                            while (true) {
                                val e = awaitPointerEvent()
                                if (e.type == PointerEventType.Release) advance()
                            }
                        }
                    },
            ) {
                Canvas(Modifier.fillMaxSize()) { frame(scale) }
                BasicText(
                    text.take(typed),
                    style = TextStyle(fontFamily = bodyFace(), fontSize = density.px(5f * scale), color = SPEECH, lineHeight = density.px(8f * scale), shadow = shadowOf(scale)),
                    modifier = Modifier.padding(start = dp(9), top = dp(8), end = dp(12)).width(dp(boxW - 21)),
                )
                // The arrow that says there is more: two pixels' bob under the end of the box.
                if (done && !last) Canvas(
                    Modifier.offset { IntOffset((boxW - 12) * scale, (boxH - 9 + (if (sin(time * 6f) > 0f) 1 else 0)) * scale) }.size(dp(6), dp(4)),
                ) { arrow(scale) }
            }
            // The choices stand on the box's lower edge at its right end, the first one lit as the one to take.
            if (done && last && choices.isNotEmpty()) Row(Modifier.endAt(((boxX + boxW - 6) * scale).toFloat(), ((boxY + boxH - 6 + lift) * scale).toFloat())) {
                choices.forEachIndexed { i, choice -> ChoiceButton(choice, i == 0, scale, density) }
            }
        }
    }
}

/** A choice as a pixel button: amber for the one to take, quiet for the rest; it sinks a pixel while pressed. */
@Composable
private fun ChoiceButton(choice: DialogueChoice, lead: Boolean, scale: Int, density: Density) {
    var hovered by remember { mutableStateOf(false) }
    var down by remember { mutableStateOf(false) }
    HoverSound(hovered)
    val press by soundOf(SoundRole.Press)
    Box(
        Modifier
            .padding(end = with(density) { (scale * 4).toDp() })
            .offset { IntOffset(0, if (down) scale else 0) }
            .cursor(CursorRole.Pressable)
            .pointerInput(choice) {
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
                                    choice.pick()
                                }
                                down = false
                                e.changes.forEach { it.consume() }
                            }
                        }
                    }
                }
            },
    ) {
        val fill = if (lead) (if (hovered) LEAD_HOT else LEAD) else (if (hovered) QUIET_HOT else QUIET)
        Canvas(Modifier.matchParentSize()) {
            val p = scale.toFloat()
            drawRect(fill)
            drawRect(lerp(fill, Color.White, 0.35f), Offset.Zero, Size(size.width, p))
            drawRect(lerp(fill, Color.White, 0.35f), Offset.Zero, Size(p, size.height))
            drawRect(lerp(fill, Color.Black, 0.35f), Offset(0f, size.height - p), Size(size.width, p))
            drawRect(lerp(fill, Color.Black, 0.35f), Offset(size.width - p, 0f), Size(p, size.height))
        }
        BasicText(
            choice.label,
            style = TextStyle(fontFamily = titleFace(), fontSize = density.px(3.5f * scale), color = if (lead) LEAD_INK else QUIET_INK),
            modifier = Modifier.padding(horizontal = with(density) { (scale * 5).toDp() }, vertical = with(density) { (scale * 3).toDp() }),
        )
    }
}

/** Places the element with its top right corner at [x], [y] in the parent's pixels. */
private fun Modifier.endAt(x: Float, y: Float): Modifier = this.layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    layout(placeable.width, placeable.height) { placeable.place((x - placeable.width).roundToInt(), y.roundToInt()) }
}

/** The box: a dark plate with a doubled border, light above and left, dark below and right, its corners cut. */
private fun DrawScope.frame(scale: Int) {
    val w = (size.width / scale).toInt()
    val h = (size.height / scale).toInt()
    fun px(x: Int, y: Int, c: Color, a: Float = 1f) = drawRect(c, Offset((x * scale).toFloat(), (y * scale).toFloat()), Size(scale.toFloat(), scale.toFloat()), a)
    for (y in 0 until h) for (x in 0 until w) {
        val corner = (x < 2 || x >= w - 2) && (y < 2 || y >= h - 2)
        if (corner && !((x == 1 || x == w - 2) && (y == 1 || y == h - 2))) continue
        val outer = x == 0 || y == 0 || x == w - 1 || y == h - 1 || corner
        val inner = x == 2 || y == 2 || x == w - 3 || y == h - 3
        val c = when {
            outer -> BORDER_DARK
            x == 1 || y == 1 -> BORDER_LIGHT
            x == w - 2 || y == h - 2 -> BORDER_MID
            inner -> BORDER_INNER
            else -> PLATE
        }
        px(x, y, c, if (c == PLATE) 0.94f else 1f)
    }
}

/** The arrow pointing on, down and to the right. */
private fun DrawScope.arrow(scale: Int) {
    fun px(x: Int, y: Int) = drawRect(ARROW, Offset((x * scale).toFloat(), (y * scale).toFloat()), Size(scale.toFloat(), scale.toFloat()))
    for (x in 0..4) px(x, 0)
    for (x in 1..3) px(x, 1)
    px(2, 2)
}

private const val DIALOGUE_WIDTH = 300
private const val DIALOGUE_HEIGHT = 46
private val PLATE = Color(0xFF100C1E)
private val BORDER_DARK = Color(0xFF050308)
private val BORDER_LIGHT = Color(0xFF6E5EA6)
private val BORDER_MID = Color(0xFF2C2448)
private val BORDER_INNER = Color(0xFF241E3C)
private val SPEECH = Color(0xFFF2EEE6)
private val ARROW = Color(0xFFFFC46B)
private val LEAD = Color(0xFFFFC46B)
private val LEAD_HOT = Color(0xFFFFD48C)
private val LEAD_INK = Color(0xFF281808)
private val QUIET = Color(0xFF2A2440)
private val QUIET_HOT = Color(0xFF3A3258)
private val QUIET_INK = Color(0xFFD6CCF0)
