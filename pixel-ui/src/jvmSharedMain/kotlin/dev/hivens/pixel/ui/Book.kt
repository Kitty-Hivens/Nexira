package dev.hivens.pixel.ui

import dev.hivens.look.motion.api.Motion
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.hivens.background.api.LedgeBoard
import dev.hivens.background.api.ledge
import dev.hivens.look.cursor.api.CursorRole
import dev.hivens.look.cursor.api.cursor
import dev.hivens.look.sound.api.SoundRole
import dev.hivens.pixelart.Art
import dev.hivens.pixelart.PixelGrid
import dev.hivens.pixelart.artHash
import dev.hivens.pixelart.imageOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** A section of a book, marked by a coloured tab on its fore edge: its [name] and the first page it starts at. */
class BookSection(val name: String, val firstPage: Int, val colour: Color)

/**
 * A book opened over the scene, for browsing: a leather cover with its stitching and metal corners, the block of pages
 * showing at its edges, thicker on the side with more pages left, ribbons hanging from the spine, a coloured tab on
 * the fore edge for each of [sections]. [pageCount] pages, two to a spread, each drawn by [page] on paper. A page turns
 * over the spine with what is printed on it, the ribbons swing as it goes. The arrow keys, a press on either half or a
 * press on a tab turn the pages, Escape or a press beside the book closes it through [onClose]. The book's top is a
 * ledge on [ledges]. It rises into view as it opens. Sized to the art grid of a window [heightPx] tall.
 */
@Composable
fun PixelBook(
    title: String,
    pageCount: Int,
    sections: List<BookSection>,
    heightPx: Int,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    ledges: LedgeBoard? = null,
    page: @Composable (index: Int, scale: Int) -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val scale = PixelGrid.scaleFor(heightPx)
        val artW = constraints.maxWidth / scale
        val artH = constraints.maxHeight / scale
        val bw = min(BOOK_WIDTH, artW - 34).let { it - it % 2 }
        val bh = min(BOOK_HEIGHT, artH - 40)
        val bx = (artW - bw) / 2 - 4
        val by = (artH - bh) / 2 - 6
        val spreads = (pageCount + 1) / 2
        var spread by remember { mutableIntStateOf(0) }
        val turn = remember { Animatable(0f) }
        var turning by remember { mutableIntStateOf(0) }
        val sway = remember { Animatable(0f) }
        val rise = remember { Animatable(1f) }
        val scope = rememberCoroutineScope()
        val focus = remember { FocusRequester() }
        val opened by soundOf(SoundRole.Open)
        val closed by soundOf(SoundRole.Close)
        val turned by soundOf(SoundRole.Turn)
        LaunchedEffect(Unit) {
            focus.requestFocus()
            opened(0f)
            rise.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow))
        }
        var closing by remember { mutableStateOf(false) }
        // The roles read here, where the motion axis can be asked, for the movements launched below.
        val pageSwap = Motion.pageSwap
        val dismiss = Motion.dismiss
        // The book sinks back out of view before it is gone, as it rose into it.
        fun close() {
            if (closing) return
            closing = true
            closed(0f)
            scope.launch {
                rise.animateTo(1f, dismiss)
                onClose()
            }
        }
        fun turnTo(target: Int) {
            val to = target.coerceIn(0, spreads - 1)
            if (to == spread || turning != 0) return
            turning = if (to > spread) 1 else -1
            scope.launch {
                // Several spreads at once riffle by in half the time of one.
                val steps = abs(to - spread)
                repeat(steps) {
                    // The page is heard on the side it goes over to.
                    turned(turning * 0.2f)
                    turn.snapTo(0f)
                    turn.animateTo(1f, if (steps > 1) tween(pageSwap.durationMs / 2) else pageSwap)
                    spread += turning
                    scope.launch { sway.snapTo(turning * 1f); sway.animateTo(0f, spring(dampingRatio = 0.25f, stiffness = Spring.StiffnessLow)) }
                }
                turn.snapTo(0f)
                turning = 0
            }
        }

        val art by produceState<ImageBitmap?>(null, bw, bh, spread, spreads, sections) {
            value = withContext(Dispatchers.Default) {
                val painted = BookArt(bw, bh, spread, spreads, sections.map { it.firstPage / 2 to it.colour.toArgb() }).paint()
                imageOf(painted.px, painted.width, painted.height)
            }
        }
        val lift = (rise.value * (artH - by)).roundToInt()
        val left = (bx - BookArt.PAD) * scale
        val top = (by - BookArt.PAD + lift) * scale
        val density = LocalDensity.current
        fun dp(art: Int) = with(density) { (art * scale).toDp() }

        // A press beside the book closes it, a press on its halves turns a page, one on a tab goes to its section.
        Box(
            Modifier
                .fillMaxSize()
                .focusRequester(focus)
                .focusable()
                .onKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                    when (e.key) {
                        Key.DirectionRight, Key.PageDown -> { turnTo(spread + 1); true }
                        Key.DirectionLeft, Key.PageUp -> { turnTo(spread - 1); true }
                        Key.Escape -> { close(); true }
                        else -> false
                    }
                }
                .pointerInput(bx, by, bw, bh, scale, sections) {
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent()
                            if (e.type != PointerEventType.Release) continue
                            val p = e.changes.first().position
                            val x = p.x / scale
                            val y = p.y / scale
                            val tab = BookArt.tabAt(x, y, bx, by, bw, sections.size)
                            when {
                                tab != null -> turnTo(sections[tab].firstPage / 2)
                                x < bx - 8 || x > bx + bw + 16 || y < by - 8 || y > by + bh + 30 -> close()
                                x < bx + bw / 2 -> turnTo(spread - 1)
                                else -> turnTo(spread + 1)
                            }
                        }
                    }
                },
        ) {
            art?.let { image ->
                Canvas(Modifier.fillMaxSize()) {
                    drawImage(image, dstOffset = IntOffset(left, top), dstSize = IntSize(image.width * scale, image.height * scale), filterQuality = FilterQuality.None)
                }
            }
            if (ledges != null) Box(Modifier.offset { IntOffset(left + BookArt.PAD * scale, top + (BookArt.PAD - 6) * scale) }.size(dp(bw), dp(1)).ledge(ledges, "book.top"))
            Ribbons(bx + bw / 2, by + bh + 4 + lift, scale, sway.value)

            val pageW = bw / 2 - 12
            val pageH = bh - 16
            val leftPage = IntOffset((bx + 8) * scale, (by + 8 + lift) * scale)
            val rightPage = IntOffset((bx + bw / 2 + 4) * scale, (by + 8 + lift) * scale)
            val t = turn.value
            // What lies open: the left page, and the right one, or what the turning sheet uncovers as it lifts.
            val shownLeft = if (turning == -1) 2 * (spread - 1) else 2 * spread
            val shownRight = if (turning == 1) 2 * (spread + 1) + 1 else 2 * spread + 1
            PageBox(shownLeft, pageCount, leftPage, dp(pageW), dp(pageH), scale) { page(it, scale) }
            PageBox(shownRight, pageCount, rightPage, dp(pageW), dp(pageH), scale) { page(it, scale) }
            if (turning != 0) {
                // The sheet in the air: its front over the half it leaves, foreshortened as it rises, then its back
                // over the half it lands on, opening out. It darkens as it stands edge on.
                val front = t < 0.5f
                val share = abs(cos(PI.toFloat() * t))
                val index = when {
                    turning == 1 && front -> 2 * spread + 1
                    turning == 1 -> 2 * (spread + 1)
                    front -> 2 * spread
                    else -> 2 * (spread - 1) + 1
                }
                val onRight = (turning == 1) == front
                PageBox(
                    index, pageCount, if (onRight) rightPage else leftPage, dp(pageW), dp(pageH), scale,
                    Modifier.graphicsLayer {
                        scaleX = ((share * pageW).roundToInt() / pageW.toFloat()).coerceAtLeast(0.02f)
                        transformOrigin = TransformOrigin(if (onRight) 0f else 1f, 0.5f)
                        translationY = -sin(PI.toFloat() * t) * 4 * scale
                    },
                    shade = (1f - share) * 0.55f,
                ) { page(it, scale) }
            }
            // The title on the spine's head, and the page numbers at the foot of each page.
            BasicText(
                title.uppercase(),
                style = TextStyle(fontFamily = titleFace(), fontSize = density.px(4f * scale), color = SPINE_INK, shadow = shadowOf(scale)),
                modifier = Modifier.centredAt(((bx + bw / 2) * scale).toFloat(), ((by - 14 + lift) * scale).toFloat()),
            )
            listOf(shownLeft to (bx + 14), shownRight to (bx + bw - 18)).forEach { (index, x) ->
                if (index in 0 until pageCount && turning == 0) BasicText(
                    "${index + 1}",
                    style = TextStyle(fontFamily = titleFace(), fontSize = density.px(3f * scale), color = PAGE_NUMBER),
                    modifier = Modifier.centredAt((x * scale).toFloat(), ((by + bh - 7 + lift) * scale).toFloat()),
                )
            }
            val current = sections.indexOfLast { it.firstPage / 2 <= spread }
            sections.forEachIndexed { i, section ->
                val tab = BookArt.tabRect(i, bx, by, bw)
                // The tab of the section open stands out its full width, the others three pixels less.
                val tabWidth = BookArt.TAB_W - (if (i == current) 0 else 3)
                Box(
                    Modifier
                        .offset { IntOffset(tab.first * scale, (tab.second + lift) * scale) }
                        .size(dp(BookArt.TAB_W), dp(BookArt.TAB_H))
                        .cursor(CursorRole.Pressable),
                )
                BasicText(
                    section.name.take(1).uppercase(),
                    style = TextStyle(fontFamily = titleFace(), fontSize = density.px(3f * scale), color = TAB_INK),
                    modifier = Modifier.centredAt(((tab.first + tabWidth / 2f) * scale), ((tab.second + 4 + lift) * scale).toFloat()),
                )
            }
        }
    }
}

/** One page's paper with its print on it, at [at], [w] by [h]; [shade] darkens it as it turns edge on. */
@Composable
private fun PageBox(
    index: Int,
    pageCount: Int,
    at: IntOffset,
    w: Dp,
    h: Dp,
    scale: Int,
    modifier: Modifier = Modifier,
    shade: Float = 0f,
    content: @Composable (Int) -> Unit,
) {
    if (index !in 0 until pageCount) return
    Box(Modifier.offset { at }.size(w, h).then(modifier)) {
        Canvas(Modifier.fillMaxSize()) { paper(scale, index) }
        content(index)
        if (shade > 0.01f) Canvas(Modifier.fillMaxSize()) { drawRect(Color(0xFF3C2814), alpha = shade) }
    }
}

/** Paper: a warm white with a faint grain, the odd foxing spot, darker towards the spine. */
private fun DrawScope.paper(scale: Int, index: Int) {
    drawRect(PAPER)
    val w = (size.width / scale).toInt()
    val h = (size.height / scale).toInt()
    val spineAtRight = index % 2 == 0
    for (y in 0 until h) for (x in 0 until w) {
        val n = artHash(x, y, index * 7 + 3)
        val fromSpine = if (spineAtRight) (w - 1 - x) else x
        val gutter = ((1f - fromSpine / 7f).coerceIn(0f, 1f)).pow(1.5f) * 0.22f
        val grain = if (n > 0.97f) 0.06f else if (n > 0.9993f) 0.2f else 0f
        val a = gutter + grain
        if (a > 0.01f) drawRect(PAPER_SHADE, Offset((x * scale).toFloat(), (y * scale).toFloat()), Size(scale.toFloat(), scale.toFloat()), a)
    }
}

/** The ribbons hanging out of the book under the spine, swinging after a page turns. */
@Composable
private fun Ribbons(spineX: Int, top: Int, scale: Int, sway: Float) {
    Canvas(Modifier.fillMaxSize()) {
        listOf(RIBBON_RED to spineX - 5, RIBBON_GOLD to spineX + 2).forEachIndexed { i, (colour, x) ->
            val hang = 14 + i * 5
            for (k in 0 until hang) {
                // A ribbon swings from where it leaves the pages: more the further down, as a pendulum hangs.
                val off = (sway * (k / hang.toFloat()).pow(1.3f) * 6f * (if (i == 0) 1f else -0.8f) + (k / 6) * (if (i == 0) -1 else 1)).roundToInt()
                for (dx in 0..2) {
                    val notch = k == hang - 1 && dx == 1
                    if (!notch) drawRect(
                        if (dx == 0) lerp(colour, Color.White, 0.15f) else if (dx == 2) lerp(colour, Color.Black, 0.2f) else colour,
                        Offset(((x + dx + off) * scale).toFloat(), ((top + k) * scale).toFloat()),
                        Size(scale.toFloat(), scale.toFloat()),
                    )
                }
            }
        }
    }
}

private fun Color.toArgb(): Int = (0xFF shl 24) or ((red * 255).roundToInt() shl 16) or ((green * 255).roundToInt() shl 8) or (blue * 255).roundToInt()

/** The book's cover, page block and tabs, painted once per spread: the block shows how far through the book it is. */
private class BookArt(val bw: Int, val bh: Int, val spread: Int, val spreads: Int, val tabs: List<Pair<Int, Int>>) {
    fun paint(): Art {
        val art = Art(bw + PAD * 2 + TAB_W + 4, bh + PAD * 2 + 6)
        val bx = PAD
        val by = PAD
        val leather = rgbOf(104, 54, 38)
        // The shadow under the book, the cover with its grain, stitching and metal corners.
        for (y in by + bh + 6 until by + bh + 10) for (x in bx - 6 until bx + bw + 10) art.put(x, y, rgbOf(0, 0, 0), 0.35f)
        for (y in by - 6 until by + bh + 7) for (x in bx - 7 until bx + bw + 7) {
            val n = artHash(x, y, 77)
            val edge = x < bx - 5 || x > bx + bw + 4 || y < by - 4 || y > by + bh + 5
            art.put(x, y, shadeOf(leather, (if (edge) 0.72f else 1f) * (0.94f + n * 0.12f)))
        }
        val stitch = rgbOf(190, 140, 100)
        for (x in bx - 4 until bx + bw + 4 step 3) { art.put(x, by - 3, stitch); art.put(x, by + bh + 4, stitch) }
        for (y in by - 2 until by + bh + 4 step 3) { art.put(bx - 5, y, stitch); art.put(bx + bw + 4, y, stitch) }
        listOf(bx - 7 to by - 6, bx + bw + 2 to by - 6, bx - 7 to by + bh + 2, bx + bw + 2 to by + bh + 2).forEach { (x, y) ->
            for (dy in 0 until 5) for (dx in 0 until 5) art.put(x + dx, y + dy, rgbOf(170, 170, 184))
            art.put(x + 1, y + 1, rgbOf(230, 230, 240)); art.put(x + 3, y + 3, rgbOf(110, 110, 124))
        }
        // The block of pages: as many edges on each side as there are leaves on it, so the book shows how far in it is.
        // Seen from above a block's edge is paper of nearly one colour, a faint line between leaves, each leaf deeper in
        // a little darker in the shade of those over it and a little shorter at its ends, so the block's corners round
        // off, and now and then a leaf standing a pixel proud of the rest.
        val read = if (spreads <= 1) 0f else spread / (spreads - 1f)
        val leftLeaves = 1 + (read * 6).roundToInt()
        val rightLeaves = 1 + ((1f - read) * 6).roundToInt()
        val spine = bx + bw / 2
        fun leaf(depth: Int, count: Int): Int {
            val base = shadeOf(rgbOf(238, 226, 198), 1f - depth / (count + 2f) * 0.22f)
            return if (depth % 2 == 1) shadeOf(base, 0.93f) else base
        }
        // The edges under the pages and beside them are one block: each leaf runs along the side and on round the corner
        // under the page, so the side and the bottom meet in one corner of paper. Only the block's outer edge rounds off
        // at the corners, and the cover shows outside it, never in between its leaves.
        val bottomLeaves = 4
        val pageBottom = by + bh - 2
        val corner = 2f
        for (y in by..pageBottom + bottomLeaves) for (x in bx - leftLeaves until bx + bw + rightLeaves) {
            val leaves = if (x < spine) leftLeaves else rightLeaves
            val outX = max(x - (bx + bw - 1), bx - x).coerceAtLeast(0)
            val outY = (y - pageBottom).coerceAtLeast(0)
            if (outX == 0 && outY == 0) continue
            if (outX > leaves || outY > bottomLeaves) continue
            // The block parts at the spine, under the gutter.
            if (outY > 0 && outX == 0 && abs(x - spine) < 2) continue
            // The block's outermost corners, top and bottom, round off over a couple of pixels.
            val cornerX = outX - max(leaves - corner, 0f)
            val cornerY = max(outY - (bottomLeaves - corner), (by + corner) - y)
            if (outX > 0 && cornerX > 0f && cornerY > 0f && cornerX * cornerX + cornerY * cornerY > corner * corner) continue
            art.put(x, y, leaf(max(outX, outY) - 1, max(leaves, bottomLeaves)))
        }
        for ((count, side) in listOf(leftLeaves to -1, rightLeaves to 1)) {
            // A leaf or two standing out of the block by a pixel along part of its edge.
            for (k in 0 until 3) {
                val from = by + 8 + (artHash(k, side, 91) * (bh - 24)).toInt()
                val length = 6 + (artHash(k, side, 92) * 14).toInt()
                val x = if (side < 0) bx - 1 - count else bx + bw + count
                // Only where it still lies under the cover's edge.
                if (count <= 5 && artHash(k, side + count, 93) > 0.45f) for (y in from until from + length) art.put(x, y, leaf(count, count))
            }
        }
        // The open pages under the print: paper curving down into the gutter, shaded towards it as each page is, so where
        // the paper shows past a page's printed area the shade runs on unbroken.
        for (x in bx until bx + bw) {
            val fromSpine = abs(x - spine).toFloat() / (bw / 2)
            val dip = ((1f - fromSpine).pow(3) * 4).roundToInt()
            val off = abs(x - spine)
            val gutter = if (off < 4) 0.3f else ((1f - (off - 4) / 7f).coerceIn(0f, 1f)).pow(1.5f) * 0.22f
            for (y in by + dip until by + bh) art.put(x, y, shadeOf(rgbOf(240, 228, 200), 1f - gutter))
            art.put(x, by + dip, rgbOf(250, 242, 222))
        }
        for (y in by + 3 until by + bh) { art.put(spine, y, rgbOf(150, 130, 100)); art.put(spine - 1, y, rgbOf(196, 178, 146)); art.put(spine + 1, y, rgbOf(204, 186, 154)) }
        // A tab on the fore edge for each section, the one this spread is in standing out further.
        tabs.forEachIndexed { i, (start, colour) ->
            val (tx, ty) = tabRect(i, bx, by, bw)
            val here = spread >= start && tabs.getOrNull(i + 1)?.first?.let { spread < it } != false
            val w = TAB_W - (if (here) 0 else 3)
            for (y in ty until ty + TAB_H) for (x in tx until tx + w) art.put(x, y, if (y == ty || x == tx + w - 1) shadeOf(colour, 1.2f) else colour)
        }
        return art
    }

    companion object {
        const val PAD = 10
        const val TAB_W = 10
        const val TAB_H = 13

        /** Where tab [i] stands, in art pixels of the window, for a book at [bx], [by], [bw] wide. */
        fun tabRect(i: Int, bx: Int, by: Int, bw: Int): Pair<Int, Int> = (bx + bw + 7) to (by + 12 + i * 18)

        fun tabAt(x: Float, y: Float, bx: Int, by: Int, bw: Int, count: Int): Int? = (0 until count).firstOrNull { i ->
            val (tx, ty) = tabRect(i, bx, by, bw)
            x in tx.toFloat()..(tx + TAB_W).toFloat() && y in ty.toFloat()..(ty + TAB_H).toFloat()
        }
    }
}

private fun rgbOf(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

private fun shadeOf(c: Int, k: Float) = rgbOf((((c shr 16) and 0xFF) * k).roundToInt(), (((c shr 8) and 0xFF) * k).roundToInt(), ((c and 0xFF) * k).roundToInt())

private const val BOOK_WIDTH = 300
private const val BOOK_HEIGHT = 168
private val PAPER = Color(0xFFF0E4C8)
private val PAPER_SHADE = Color(0xFF8C6E46)
private val SPINE_INK = Color(0xFFF2E2C0)
private val PAGE_NUMBER = Color(0xFF826450)
private val TAB_INK = Color(0xFF2A1A10)
private val RIBBON_RED = Color(0xFFC43636)
private val RIBBON_GOLD = Color(0xFFE6AA3C)
