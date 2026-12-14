package dev.hivens.sky

import dev.hivens.look.motion.api.Motion
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.hivens.background.api.LedgeBoard
import dev.hivens.background.api.ledge
import dev.hivens.pixelart.PixelGrid
import dev.hivens.pixelart.imageOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import kotlin.math.sin
import dev.hivens.pixel.ui.bodyFace
import dev.hivens.pixel.ui.centredAt
import dev.hivens.pixel.ui.lerp
import dev.hivens.pixel.ui.px
import dev.hivens.pixel.ui.shadowOf

/**
 * The places as floating islands by day, each with its landmark, drifting gently up and down. An island the pointer
 * comes over rises a little and its name brightens, and a press on it opens the place. The top of every island is a
 * ledge the village's snow settles on. Presses beside the islands go on through to the scene.
 */
@Composable
internal fun DayIslands(
    places: List<SkyPlace>,
    ledges: LedgeBoard?,
    onOpen: (String) -> Unit,
    time: State<Float>,
    winter: Boolean,
    hands: SkyHands,
    hand: (Boolean) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val heightPx = constraints.maxHeight
        val widthPx = constraints.maxWidth
        if (widthPx <= 0 || heightPx <= 0) return@BoxWithConstraints
        val scale = PixelGrid.scaleFor(heightPx)
        val zone = Zone(widthPx / scale.toFloat(), heightPx / scale.toFloat())
        // The places take the islands in their order, each island its landmark by the place's hint.
        val chart = remember(places) { SkyChart(places) }
        val placed = chart.islands
        val shown = zone.islands.take(placed.size)
        val at = shown.map { Spot(zone.x(it.x).roundToInt(), zone.y(it.y).roundToInt()) }
        // Every island lit from the upper left, as pixel art lights what it draws, so none of them turns about as the
        // sun crosses. Painted off the drawing thread, again only for the season.
        val painted by produceState<List<Pair<IslandPainter, ImageBitmap>>?>(null, winter, shown, placed) {
            value = withContext(Dispatchers.Default) {
                shown.mapIndexed { i, island ->
                    val painter = IslandPainter(island, i, placed[i].hint, IslandLook(winter, sunRight = false))
                    val art = painter.paint()
                    painter to imageOf(art.px, art.width, art.height)
                }
            }
        }

        var pointer by remember { mutableStateOf<Offset?>(null) }
        var pressed by remember { mutableStateOf<String?>(null) }
        fun islandAt(screen: Offset): Int? {
            val x = screen.x / scale
            val y = screen.y / scale
            return shown.indices.firstOrNull { i ->
                val half = shown[i].half
                x in (at[i].x - half - 2f)..(at[i].x + half + 2f) && y in (at[i].y - 22f)..(at[i].y + half * 1.1f)
            }
        }
        val hovered = pointer?.let { islandAt(it) }
        val lifts = shown.indices.map { i -> animateFloatAsState(if (i == hovered) 1f else 0f, if (i == hovered) Motion.emphasis else Motion.fade, label = "lift").value }

        val t = time.value
        // Whole art pixels only: an island bobs a pixel up or down and rises three when hovered, never a fraction.
        val rise = shown.indices.map { i -> (sin(t * 0.55f + i * 1.3f) * 1.2f).roundToInt() + (lifts[i] * 3f).roundToInt() }

        SideEffect {
            hands.move = { pointer = it }
            hands.press = { p -> islandAt(p)?.let { placed[it].id }.also { pressed = it } != null }
            hands.release = { p ->
                val place = islandAt(p)?.let { placed[it].id }
                if (place != null && place == pressed) onOpen(place)
                pressed = null
            }
            hand(hovered != null)
        }
        Canvas(Modifier.fillMaxSize()) {
            painted?.forEachIndexed { i, (painter, image) ->
                drawImage(
                    image,
                    dstOffset = IntOffset((at[i].x - painter.cx) * scale, (at[i].y - painter.top - rise[i]) * scale),
                    dstSize = IntSize(image.width * scale, image.height * scale),
                    filterQuality = FilterQuality.None,
                )
            }
        }

        val density = LocalDensity.current
        if (ledges != null) shown.forEachIndexed { i, island ->
            // The ground the landmark stands on, as far out as the snow cap stays level: past that the cap droops over the
            // shoulders, and snow lying at the top's height there would hang in the air.
            val reach = ((island.half + 2) * 0.8f).roundToInt()
            val left = (at[i].x - reach) * scale
            val top = (at[i].y - rise[i]) * scale
            Box(
                Modifier
                    .offset { IntOffset(left, top) }
                    .size(with(density) { (reach * 2 * scale).toDp() }, with(density) { scale.toDp() })
                    .ledge(ledges, "sky.island.${placed[i].id}"),
            )
        }

        val body = bodyFace()
        shown.forEachIndexed { i, island ->
            val lift = lifts[i]
            BasicText(
                placed[i].label,
                style = TextStyle(
                    fontFamily = body,
                    fontSize = density.px(5f * scale + lift * scale),
                    color = lerp(ISLAND_LABEL, ISLAND_LABEL_LIT, lift),
                    shadow = shadowOf(scale),
                ),
                modifier = Modifier.centredAt((at[i].x * scale).toFloat(), ((at[i].y + island.half * 1.25f + 10 - rise[i]) * scale)),
            )
        }
    }
}

private val ISLAND_LABEL = Color(0xE6FFFFFF)
private val ISLAND_LABEL_LIT = Color(0xFFFFECBE)
