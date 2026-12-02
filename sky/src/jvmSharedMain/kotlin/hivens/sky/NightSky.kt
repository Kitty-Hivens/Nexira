package hivens.sky

import hivens.look.motion.api.Motion
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp as mixColours
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import hivens.background.api.LedgeBoard
import hivens.background.api.ledge
import hivens.pixelart.PixelGrid
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The places as stars in constellations over the night. A constellation the pointer comes near lights up: its figure
 * draws itself dot by dot, its stars warm and widen, and its name stands under it with the places it holds. A press
 * on a place's star opens the place. Presses anywhere else go on through to the scene.
 */
@Composable
internal fun NightSky(places: List<SkyPlace>, words: (String) -> String, ledges: LedgeBoard?, onOpen: (String) -> Unit, time: State<Float>, hands: SkyHands, hand: (Boolean) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val heightPx = constraints.maxHeight
        val widthPx = constraints.maxWidth
        if (widthPx <= 0 || heightPx <= 0) return@BoxWithConstraints
        val scale = PixelGrid.scaleFor(heightPx)
        val zone = Zone(widthPx / scale.toFloat(), heightPx / scale.toFloat())
        val chart = remember(places) { SkyChart(places) }
        val sky = remember(scale, widthPx, heightPx, chart) { SkyLayout(zone, chart) }

        var pointer by remember { mutableStateOf<Offset?>(null) }
        var pressed by remember { mutableStateOf<String?>(null) }
        val art = pointer?.let { Offset(it.x / scale, it.y / scale) }
        val hoveredStar = art?.let { sky.placeStarNear(it) }
        val hovered = hoveredStar?.first?.takeIf { it >= 0 } ?: art?.let { sky.constellationNear(it) }
        var shown by remember { mutableStateOf<Int?>(null) }
        if (hovered != null) shown = hovered
        val lit = SkyMap.constellations.indices.map { i ->
            animateFloatAsState(if (i == hovered) 1f else 0f, animationSpec = if (i == hovered) Motion.reveal else Motion.fade, label = "lit").value
        }

        SideEffect {
            hands.move = { pointer = it }
            hands.press = { at -> sky.placeStarNear(Offset(at.x / scale, at.y / scale))?.second?.id.also { pressed = it } != null }
            hands.release = { at ->
                val place = sky.placeStarNear(Offset(at.x / scale, at.y / scale))?.second?.id
                if (place != null && place == pressed) onOpen(place)
                pressed = null
            }
            hand(hoveredStar != null)
        }
        Canvas(Modifier.fillMaxSize()) {
            val t = time.value
            SkyMap.constellations.forEachIndexed { i, c ->
                if (!chart.shows(i)) return@forEachIndexed
                val at = sky.stars[i]
                c.lines.forEach { (a, b) -> figureLine(at[a], at[b], lit[i], scale) }
                c.stars.indices.forEach { k ->
                    if (chart.place(i, k) != null) sectionStar(at[k], lit[i], t + k * 1.7f + i, scale)
                    else minorStar(at[k], lit[i], t + k * 2.3f + i * 0.7f, scale)
                }
            }
            sky.lone.forEachIndexed { j, at -> sectionStar(at, 0f, t + j * 2.9f, scale) }
        }

        val density = LocalDensity.current
        val body = bodyFace()
        val title = titleFace()
        @Composable
        fun Label(place: SkyPlace, at: Spot, warm: Float) {
            BasicText(
                place.label,
                style = TextStyle(fontFamily = body, fontSize = density.px(5f * scale + warm * scale), color = lerp(LABEL, LABEL_LIT, warm), shadow = shadowOf(scale)),
                modifier = Modifier.centredAt((at.x * scale).toFloat(), ((at.y + 11) * scale).toFloat()),
            )
        }
        SkyMap.constellations.indices.forEach { i ->
            sky.stars[i].forEachIndexed { k, at -> chart.place(i, k)?.let { Label(it, at, lit[i]) } }
        }
        chart.lone.forEachIndexed { j, place -> Label(place, sky.lone[j], 0f) }

        val index = shown
        if (index != null && lit[index] > 0.01f) {
            val c = SkyMap.constellations[index]
            val anchor = sky.titleAnchor(index)
            TitlePanel(
                c, words(c.name), chart.placesOf(index), title, body, scale, density, ledges, "sky.title.$index",
                Modifier.centredAt(anchor.x * scale, anchor.y * scale).alpha(lit[index]),
            )
        }
    }
}

/** Where each constellation's stars and the lone stars stand in art pixels for one zone, and what the pointer is near. */
private class SkyLayout(zone: Zone, private val chart: SkyChart) {
    val stars: List<List<Spot>> = SkyMap.constellations.mapIndexed { i, c ->
        if (!zone.narrow) {
            c.stars.map { Spot(zone.x(it.x).roundToInt(), zone.y(it.y).roundToInt()) }
        } else {
            // The figure keeps its shape and size from the wide layout, moved to its own corner of the narrow one.
            val (ax, ay) = SkyMap.anchorsNarrow[i]
            val x0 = c.stars.minOf { it.x }
            val y0 = c.stars.minOf { it.y }
            c.stars.map { Spot((zone.x(ax) + (it.x - x0) * zone.wide).roundToInt(), (zone.y(ay) + (it.y - y0) * zone.height).roundToInt()) }
        }
    }
    /** Where the lone stars stand, one for each of the chart's lone places. */
    val lone: List<Spot> = chart.lone.indices.map { j -> SkyMap.lone[j].let { (x, y) -> Spot(zone.x(x).roundToInt(), zone.y(y).roundToInt()) } }

    private val bounds = stars.map { s -> floatArrayOf(s.minOf { it.x } - 8f, s.minOf { it.y } - 8f, s.maxOf { it.x } + 8f, s.maxOf { it.y } + 14f) }

    /**
     * The place whose star is nearest [at], within reach of a press, with its constellation's index, or -1 for a lone
     * star.
     */
    fun placeStarNear(at: Offset): Pair<Int, SkyPlace>? {
        var best: Pair<Int, SkyPlace>? = null
        var bestDistance = REACH
        fun consider(i: Int, place: SkyPlace, star: Spot) {
            val d = hypot(at.x - star.x, at.y - star.y)
            if (d < bestDistance) {
                bestDistance = d
                best = i to place
            }
        }
        SkyMap.constellations.indices.forEach { i -> stars[i].forEachIndexed { k, star -> chart.place(i, k)?.let { consider(i, it, star) } } }
        chart.lone.forEachIndexed { j, place -> consider(-1, place, lone[j]) }
        return best
    }

    /** The constellation shown whose figure [at] lies within. */
    fun constellationNear(at: Offset): Int? =
        bounds.indices.firstOrNull { i -> chart.shows(i) && bounds[i].let { b -> at.x in b[0]..b[2] && at.y in b[1]..b[3] } }

    /** Where the name of constellation [i] stands: under its places, in the middle between them. */
    fun titleAnchor(i: Int): Offset {
        val c = SkyMap.constellations[i]
        val placed = c.stars.indices.filter { chart.place(i, it) != null }.map { stars[i][it] }
        val x = placed.map { it.x }.average().toFloat()
        val y = stars[i].maxOf { it.y } + 26f
        return Offset(x, y)
    }

    private companion object {
        const val REACH = 10f
    }
}

/** A point in art pixels. */
internal data class Spot(val x: Int, val y: Int)

/**
 * The name of a constellation as a star chart gives it: an ornament rule with a diamond, which the snow settles on,
 * the name in capitals, its Latin name, and the places it holds with a pixel star between them.
 */
@Composable
private fun TitlePanel(
    c: Constellation,
    name: String,
    places: List<SkyPlace>,
    title: FontFamily,
    body: FontFamily,
    scale: Int,
    density: Density,
    ledges: LedgeBoard?,
    ledgeId: String,
    modifier: Modifier,
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        val rule = with(density) { (scale * 86f).toDp() }
        val pixel = with(density) { scale.toFloat().toDp() }
        Box(Modifier.width(rule).height(pixel * 5)) {
            Canvas(Modifier.matchParentSize()) { ornament(scale) }
            // The ledge is the rule itself, the third row down, so the snow lies on the line and not above it.
            if (ledges != null) Box(Modifier.padding(top = pixel * 2).width(rule).height(pixel).ledge(ledges, ledgeId))
        }
        BasicText(
            name.uppercase(),
            style = TextStyle(fontFamily = title, fontSize = density.px(8f * scale), color = TITLE, letterSpacing = density.px(scale.toFloat()), shadow = shadowOf(scale)),
            modifier = Modifier.padding(top = pixel * 3),
        )
        BasicText(
            c.latin,
            style = TextStyle(fontFamily = body, fontSize = density.px(5f * scale), color = LATIN, shadow = shadowOf(scale)),
            modifier = Modifier.padding(top = pixel * 2),
        )
        Row(Modifier.padding(top = pixel * 3), verticalAlignment = Alignment.CenterVertically) {
            places.forEachIndexed { k, place ->
                if (k > 0) Canvas(Modifier.padding(horizontal = pixel * 4).size(pixel * 5)) { separatorStar(scale) }
                BasicText(
                    place.label.uppercase(),
                    style = TextStyle(fontFamily = title, fontSize = density.px(4f * scale), color = SECTIONS, shadow = shadowOf(scale)),
                )
            }
        }
    }
}

// ── Drawing in art pixels ─────────────────────────────────────────────────

private fun DrawScope.dot(x: Int, y: Int, c: Color, a: Float, scale: Int) {
    if (a <= 0.004f) return
    drawRect(c, Offset((x * scale).toFloat(), (y * scale).toFloat()), Size(scale.toFloat(), scale.toFloat()), a.coerceIn(0f, 1f))
}

/**
 * A place's star: a four-pointed sparkle with diagonal glints and a dithered glow, warmer and wider as it is [lit]. It
 * is gold even at rest and its glow breathes slowly, so on a snowy night it never passes for one more white flake.
 */
private fun DrawScope.sectionStar(at: Spot, lit: Float, phase: Float, scale: Int) {
    val glow = lerp(GLOW_REST, GLOW_WARM, lit)
    val reach = 8 + (lit * 4).roundToInt()
    val twinkle = 0.78f + 0.22f * sin(phase * 0.8f)
    for (dy in -reach..reach) for (dx in -reach..reach) {
        val d = sqrt((dx * dx + dy * dy).toFloat())
        val a = (0.32f + lit * 0.18f) * (1f - d / reach).coerceAtLeast(0f).pow(1.5f) * twinkle
        if (d > 1.5f && PixelGrid.bayer(at.x + dx, at.y + dy) < a * 1.8f) dot(at.x + dx, at.y + dy, glow, a, scale)
    }
    val arm = 4 + (lit * 2).roundToInt() + (if (sin(phase * 0.9f) > 0.7f) 1 else 0)
    for (i in -arm..arm) {
        val fade = 1f - abs(i).toFloat() / (arm + 1)
        dot(at.x + i, at.y, STAR_ARM, fade, scale)
        dot(at.x, at.y + i, STAR_ARM, fade, scale)
    }
    for (i in 1..(arm / 2)) {
        val fade = 0.6f - i * 0.15f
        dot(at.x + i, at.y + i, glow, fade, scale); dot(at.x - i, at.y - i, glow, fade, scale)
        dot(at.x + i, at.y - i, glow, fade, scale); dot(at.x - i, at.y + i, glow, fade, scale)
    }
    dot(at.x, at.y, Color.White, 1f, scale); dot(at.x + 1, at.y, Color.White, 1f, scale)
    dot(at.x, at.y + 1, Color.White, 1f, scale); dot(at.x + 1, at.y + 1, CORE, 1f, scale)
}

/** A star that only finishes the figure: one pixel, a small cross when lit, twinkling. */
private fun DrawScope.minorStar(at: Spot, lit: Float, phase: Float, scale: Int) {
    val c = lerp(MINOR, MINOR_LIT, lit)
    val twinkle = 0.6f + 0.4f * (0.5f + 0.5f * sin(phase))
    dot(at.x, at.y, c, max(twinkle * 0.8f, lit), scale)
    val arm = 0.45f * lit
    dot(at.x - 1, at.y, c, arm, scale); dot(at.x + 1, at.y, c, arm, scale)
    dot(at.x, at.y - 1, c, arm, scale); dot(at.x, at.y + 1, c, arm, scale)
}

/** A line of the figure: faint dots at rest, and when lit, a warm dotted line that draws itself from one end. */
private fun DrawScope.figureLine(from: Spot, to: Spot, lit: Float, scale: Int) {
    val steps = max(abs(to.x - from.x), abs(to.y - from.y))
    if (steps < 7) return
    for (i in 3..steps - 3) {
        val x = from.x + (to.x - from.x) * i / steps
        val y = from.y + (to.y - from.y) * i / steps
        val drawn = i.toFloat() / steps <= lit * 1.15f
        if (drawn && lit > 0.02f) {
            if (i % 4 != 0) dot(x, y, LINE_WARM, 0.75f * lit, scale)
        } else if (i % 3 == 0) {
            dot(x, y, LINE_COOL, 0.22f, scale)
        }
    }
}

/** A rule with a diamond in its middle, the width of the canvas, three art pixels below its top. */
private fun DrawScope.ornament(scale: Int) {
    val w = (size.width / scale).toInt()
    val mid = w / 2
    for (x in 0 until w) if (abs(x - mid) > 3) dot(x, 2, ORNAMENT, if (abs(x - mid) > w / 2 - 6) 0.5f else 1f, scale)
    for (d in 0..2) for (x in mid - (2 - d)..mid + (2 - d)) { dot(x, 2 - d, ORNAMENT, 1f, scale); dot(x, 2 + d, ORNAMENT, 1f, scale) }
    dot(mid, 2, CORE, 1f, scale)
}

/** The small star set between the places of a constellation. */
private fun DrawScope.separatorStar(scale: Int) {
    for (i in 0..4) { dot(2, i, ORNAMENT, 1f, scale); dot(i, 2, ORNAMENT, 1f, scale) }
    dot(2, 2, CORE, 1f, scale)
}

// ── Text placement and colour ─────────────────────────────────────────────

/** Places the element with its top edge's middle at [x], [y] in the parent's pixels. */
internal fun Modifier.centredAt(x: Float, y: Float): Modifier = this.layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    layout(placeable.width, placeable.height) { placeable.place((x - placeable.width / 2f).roundToInt(), y.roundToInt()) }
}

/** A text size of [px] screen pixels, at the person's text scale of one, which grows it where they set it larger. */
internal fun Density.px(px: Float): TextUnit = (px / density).sp

/** A hard shadow one art pixel down and to the right, as pixel text carries it. */
internal fun shadowOf(scale: Int): Shadow = Shadow(SHADOW, Offset(scale * 0.66f, scale * 0.66f), 0f)

internal fun lerp(a: Color, b: Color, t: Float): Color = mixColours(a, b, t.coerceIn(0f, 1f))

private val CORE = Color(0xFFFFFAEC)
private val GLOW_REST = Color(0xFFFFDCA0)
private val GLOW_WARM = Color(0xFFFFC064)
private val STAR_ARM = Color(0xFFFFEEC4)
private val MINOR = Color(0xFFE6DCC4)
private val MINOR_LIT = Color(0xFFFFE8BE)
private val LINE_COOL = Color(0xFFAAB4E6)
private val LINE_WARM = Color(0xFFFFD696)
private val ORNAMENT = Color(0xFFFFCE82)
private val LABEL = Color(0xBEC4CAEC)
private val LABEL_LIT = Color(0xFFFFE0A0)
private val TITLE = Color(0xFFFFE2AA)
private val LATIN = Color(0xFFCEC4EC)
private val SECTIONS = Color(0xFFD6CCF0)
internal val SHADOW = Color(0xD20A0814)
