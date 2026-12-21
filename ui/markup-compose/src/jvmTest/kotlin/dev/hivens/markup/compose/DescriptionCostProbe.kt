package dev.hivens.markup.compose

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import dev.hivens.toolkit.compose.TestScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.dp
import dev.hivens.ui.nx.NxText
import dev.hivens.themes.Themes
import dev.hivens.ui.FRAME_NANOS
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxThemed
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Image
import org.jsoup.Jsoup
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

/**
 * What a description costs the thread that composes it, measured against its size.
 *
 * Both parses are off the composition already, so what is left on it is building the tree
 * the parsed body describes and measuring the text in it. That is paid in one frame,
 * because the whole body is composed the moment the parse lands, and in the running
 * launcher that thread is also the one drawing everything else.
 *
 * Printed rather than asserted tightly: the numbers are the machine's, and a ceiling tight
 * enough to be interesting would fail on a shared runner. The assertions catch a body that
 * never reached the composition, which is how a measurement of nothing reads as a fast one.
 *
 * The instrument is kept out of the measurement, which it was not at first. Reading the ink
 * of every frame copies the whole image, and the garbage from that stalled the frames being
 * timed: the first numbers this printed were five to ten times the real ones, highest where
 * the frames were most numerous. The ink is read once now, at the end.
 */
@Tag("integration")
class DescriptionCostProbe {

    /** One section of a catalogue description: a heading, prose, a list, a table, a folded block. */
    private fun section(n: Int): String =
        """
        ## Section $n

        A paragraph of the kind a catalogue description is made of, with a [link](https://example.invalid/$n),
        some `inline code` and **emphasis** in it, long enough to wrap at any width a page gives it.

        - first point of section $n
        - second point, with `code` in it
        - third point

        | Option | Default | What it does |
        |--------|---------|--------------|
        | one    | on      | the first thing |
        | two    | off     | the second thing |

        <details>
        <summary>More about section $n</summary>

        Folded prose, which the renderer composes whether or not it is open.

        </details>
        """.trimIndent()


    /** A document made of the blocks that hold something while they are composed. */
    private val SCROLL_BACK_BODY: String = buildString {
        // Enough inside the fold that opening it moves the whole page, so a click that only
        // lit the header up cannot be mistaken for a click that opened it.
        append("<details>\n<summary>A fold the reader opens</summary>\n\n")
        append((1..20).joinToString("\n\n") { "Folded paragraph ${'$'}it, which is on the page only once the reader has unfolded it." })
        append("\n\n</details>\n\n")
        append("![a picture]($RED_PIXEL)\n\n")
        append(
            """
            | Option | Default |
            |--------|---------|
            | one    | on      |
            """.trimIndent(),
        )
        append("\n\n")
        append((1..300).joinToString("\n\n") { "Paragraph ${'$'}it, so the fold at the top is far out of the list and certainly disposed." })
    }

    private fun body(sections: Int): String = (1..sections).joinToString("\n\n") { section(it) }

    /**
     * [whole] composes the body in one piece, the way a description embedded in a page that
     * scrolls has to be. Otherwise the description scrolls itself and only the blocks on
     * screen are composed, which is what the two panes showing one now do.
     */
    @OptIn(ExperimentalComposeUiApi::class)
    private fun cost(markdown: String, whole: Boolean = true): Cost {
        val htmlStart = System.nanoTime()
        val html = markdownToHtml(markdown)
        val htmlMs = (System.nanoTime() - htmlStart) / 1_000_000

        val domStart = System.nanoTime()
        val nodes = Jsoup.parse(html).body().select("*").size
        val domMs = (System.nanoTime() - domStart) / 1_000_000

        val scene = TestScene(1100, 1600, density = Density(1f)) {
            NxThemed(Themes.default, dark = true) {
                Box(Modifier.fillMaxSize().background(NxColor.page)) {
                    if (whole) {
                        Box(Modifier.verticalScroll(rememberScrollState()).padding(32.dp)) {
                            MarkdownHtml(markdown = markdown, modifier = Modifier.fillMaxWidth(), onLink = {})
                        }
                    } else {
                        MarkdownPage(
                            markdown = markdown,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(32.dp),
                            onLink = {},
                        )
                    }
                }
            }
        }
        var slowestMs = 0L
        var frames = 0
        var ink = 0.0
        try {
            val deadline = System.nanoTime() + SETTLE_TIMEOUT_NANOS
            var frameNanos = 0L
            var quiet = 0
            // Every frame is rendered, including the empty ones: a scene's own coroutines
            // run inside its render, so a loop that waited for an invalidation before
            // drawing waited for a parse that could not finish. The empty frames cost
            // nothing, and the one the parsed body lands in is the slowest of them, which
            // is the number this probe is about.
            //
            // A parse that has not landed yet leaves a scene with nothing to ask for, which
            // looks exactly like a settled one. A floor of frames was not enough to tell
            // them apart: on a shared runner the largest description had not landed after
            // forty of them, the loop stopped, and the measurement read a blank page. So
            // before the scene counts as settled the page is asked whether the body is on
            // it, and the loop goes on until it is or the deadline passes. The ink is read
            // only at that moment, since reading it copies the whole image. Any ink will do,
            // since a page still parsing has none: sixty headings, or sixty pictures of one
            // pixel, never cover the share a page of prose does.
            while (true) {
                val started = System.nanoTime()
                val frame = scene.render(frameNanos)
                val ms = (System.nanoTime() - started) / 1_000_000
                if (ms > slowestMs) slowestMs = ms
                frames += 1
                quiet = if (scene.hasInvalidations()) 0 else quiet + 1
                frame.close()
                frameNanos += FRAME_NANOS
                Thread.sleep(5)
                if (frames >= FRAME_FLOOR && quiet >= QUIET_FRAMES) {
                    val check = scene.render(frameNanos)
                    val landed = inkFraction(check) > 0.0
                    check.close()
                    if (landed || System.nanoTime() >= deadline) break
                    quiet = 0
                }
            }
            // Read once, at the end: reading the ink copies the whole image, which costs
            // more than the renders this probe is measuring.
            val last = scene.render(frameNanos)
            ink = inkFraction(last)
            last.close()
        } finally {
            scene.close()
        }
        return Cost(markdown.length, html.length, nodes, htmlMs, domMs, slowestMs, frames, ink)
    }

    private data class Cost(
        val markdownChars: Int,
        val htmlChars: Int,
        val nodes: Int,
        val htmlMs: Long,
        val domMs: Long,
        val slowestFrameMs: Long,
        val frames: Int,
        val ink: Double,
    )

    /** Share of sampled pixels that are not the page ground: text, rules, planes. */
    private fun inkFraction(frame: Image): Double = Bitmap.makeFromImage(frame).use { bmp ->
        val ground = bmp.getColor(2, 2)
        var ink = 0
        var sampled = 0
        var y = 0
        while (y < bmp.height) {
            var x = 0
            while (x < bmp.width) {
                if (bmp.getColor(x, y) != ground) ink++
                sampled++
                x += 4
            }
            y += 4
        }
        ink.toDouble() / sampled
    }

    /**
     * The block kinds a catalogue description is built of, one of each, so a body of sixty
     * of them says what that kind costs. Measured apart because the kinds are not alike:
     * a paragraph is one text, a table measures its cells against each other, and a folded
     * block composes what it hides.
     */
    private val kinds: List<Pair<String, (Int) -> String>> = listOf(
        "heading" to { n: Int -> "## Heading $n" },
        "prose" to { n: Int ->
            "Paragraph $n, of the length a description is written in, long enough to wrap at any width a page gives it and then some."
        },
        "prose, marked up" to { n: Int ->
            "Paragraph $n with a [link](https://example.invalid/$n), some `inline code`, **bold** and *italic* in it, wrapping as prose does."
        },
        "list of three" to { n: Int -> "- first of $n\n- second of $n\n- third of $n" },
        "code block" to { n: Int -> "```\nfun block$n() = $n\n```" },
        "table, three by three" to { n: Int ->
            """
            | Option $n | Default | What it does |
            |-----------|---------|--------------|
            | one       | on      | the first thing |
            | two       | off     | the second thing |
            | three     | on      | the third thing |
            """.trimIndent()
        },
        "folded block" to { n: Int ->
            "<details>\n<summary>Folded $n</summary>\n\nProse inside the fold, composed whether or not it is open.\n\n</details>"
        },
        "picture" to { n: Int -> "![shot $n]($RED_PIXEL)" },
    )

    /**
     * The same work, over and over, for a sampling profiler to see.
     *
     * One pass through the sizes gives a profiler a few hundred samples, which names the
     * busy methods but weighs them badly. With `-Dnexira.probe.loops=N` this composes the
     * heaviest body N times and nothing else, so a recording is almost all the path under
     * measurement. Off by default: one loop is one more measurement of the same thing.
     */
    @Test
    fun `the heaviest body, composed as often as a profiler needs`() {
        val loops = System.getProperty("nexira.probe.loops")?.toIntOrNull() ?: 1
        val mixed = body(48)
        val of = kinds.toMap()
        val heaviest = listOf("table, three by three", "picture").map { kind ->
            (1..BLOCKS).joinToString("\n\n") { n -> checkNotNull(of[kind])(n) }
        }
        cost(mixed)
        repeat(loops) {
            cost(mixed)
            heaviest.forEach { cost(it) }
        }
    }


    /**
     * What scrolling a long description costs, each way of composing it.
     *
     * The list composes a block as it arrives and disposes it when it leaves, so what the one
     * frame no longer pays for is paid again, a few blocks at a time, whenever the reader moves.
     * That is the trade this measures: against the whole body composed once, which costs
     * everything up front and then nothing to scroll.
     */
    @OptIn(ExperimentalComposeUiApi::class)
    private fun scrollCost(markdown: String, whole: Boolean): Scroll {
        val scroll = ScrollState(0)
        val list = LazyListState()
        val scene = TestScene(1100, 1600, density = Density(1f)) {
            NxThemed(Themes.default, dark = true) {
                Box(Modifier.fillMaxSize().background(NxColor.page)) {
                    if (whole) {
                        Box(Modifier.verticalScroll(scroll).padding(32.dp)) {
                            MarkdownHtml(markdown = markdown, modifier = Modifier.fillMaxWidth(), onLink = {})
                        }
                    } else {
                        MarkdownPage(
                            markdown = markdown,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(32.dp),
                            state = list,
                            onLink = {},
                        )
                    }
                }
            }
        }
        try {
            var t = 0L
            repeat(FRAME_FLOOR) {
                scene.render(t).close()
                t += FRAME_NANOS
                Thread.sleep(5)
            }
            fun run(step: Float): List<Long> {
                val frames = ArrayList<Long>(SCROLL_FRAMES)
                repeat(SCROLL_FRAMES) {
                    // Raw, not a gesture: a probe wants one known step per frame and not a
                    // fling's own curve on top of it.
                    // On the scene's thread, as a wheel's step arrives: a list remeasures inside the call.
                    scene.onSceneThread { if (whole) scroll.dispatchRawDelta(step) else list.dispatchRawDelta(step) }
                    val started = System.nanoTime()
                    scene.render(t).close()
                    frames += (System.nanoTime() - started) / 1_000_000
                    t += FRAME_NANOS
                }
                return frames
            }
            return Scroll(down = run(SCROLL_STEP), up = run(-SCROLL_STEP))
        } finally {
            scene.close()
        }
    }

    private data class Scroll(val down: List<Long>, val up: List<Long>)

    private fun List<Long>.mean(): Double = if (isEmpty()) 0.0 else sum().toDouble() / size

    private fun List<Long>.at(share: Double): Long = if (isEmpty()) 0L else sorted()[((size - 1) * share).toInt()]

    @Test
    fun `what scrolling a long description costs, each way of composing it`() {
        val markdown = body(150)
        println("scrolling 86 KB, ${SCROLL_FRAMES} frames at ${SCROLL_STEP.toInt()} px, each way")
        println("path            down mean  down p95  down worst    up mean  up p95  up worst")
        listOf(true to "whole body", false to "on screen only").forEach { (whole, name) ->
            val s = scrollCost(markdown, whole)
            println(
                "%-15s %9.1f %9d %11d %10.1f %7d %9d".format(
                    name,
                    s.down.mean(),
                    s.down.at(0.95),
                    s.down.max(),
                    s.up.mean(),
                    s.up.at(0.95),
                    s.up.max(),
                ),
            )
        }
    }


    /**
     * What the reader sees after scrolling away from a block and back to it.
     *
     * A list disposes what leaves the screen, so anything a block was holding in composition is
     * gone when it returns: a fold the reader opened, a picture's own proportions, a picture
     * that had already arrived. If any of that comes back differently, the page flickers under
     * the reader's hand, which is a worse fault than the one the list was brought in to fix.
     *
     * Measured as pixels: the top of the document is photographed, the list is scrolled far away
     * and back to exactly where it was, and the two frames are compared. Anything above a
     * rounding difference is something the reader would see change.
     *
     * The two steps that set the page up are checked against the layout and not against pixels.
     * The share of pixels an opened fold moves is a share of the page's ink, which is how the
     * text happened to rasterise, and a threshold under it fails on a machine whose glyphs cover
     * slightly less: this read 21.9 and 22.7 per cent against a floor of 20 and went under it on
     * another platform. What is actually being asked is whether the fold opened and whether the
     * page scrolled, and the layout answers both exactly. The shares are still printed, as a
     * measurement rather than a gate.
     */
    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun `scrolling away and back brings the same page back`() {
        val markdown = SCROLL_BACK_BODY
        listOf(true to "whole body", false to "on screen only").forEach { (whole, name) ->
            val scroll = ScrollState(0)
            val list = LazyListState()
            val scene = TestScene(1100, 1600, density = Density(1f)) {
                NxThemed(Themes.default, dark = true) {
                    Box(Modifier.fillMaxSize().background(NxColor.page)) {
                        if (whole) {
                            Box(Modifier.verticalScroll(scroll).padding(32.dp)) {
                                MarkdownHtml(markdown = markdown, modifier = Modifier.fillMaxWidth(), onLink = {})
                            }
                        } else {
                            MarkdownPage(
                                markdown = markdown,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(32.dp),
                                state = list,
                                onLink = {},
                            )
                        }
                    }
                }
            }
            try {
                var t = 0L
                fun pump(times: Int) = repeat(times) {
                    scene.render(t).close()
                    t += FRAME_NANOS
                    Thread.sleep(5)
                }
                fun move(by: Float) {
                    if (whole) scroll.dispatchRawDelta(by) else list.dispatchRawDelta(by)
                }
                // What an opened fold adds to the layout. The whole body grows by everything that
                // was unfolded, and in the list the fold is the first item, so its own height is
                // the answer. Either way the number is hundreds of pixels against a click that
                // missed, which adds none.
                fun foldHeight(): Int =
                    if (whole) scroll.maxValue else list.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: 0
                fun awayFromTop(): Int = if (whole) scroll.value else list.firstVisibleItemIndex

                pump(FRAME_FLOOR)
                val shut = foldHeight()
                val closed = pixels(scene.render(t))
                // The reader opens the fold. Nothing in the document says it is open, so what
                // holds it open is state the composition is carrying, which is the whole point:
                // a block that is disposed and composed again has to come back open.
                scene.sendPointerEvent(PointerEventType.Press, Offset(FOLD_X, FOLD_Y))
                scene.sendPointerEvent(PointerEventType.Release, Offset(FOLD_X, FOLD_Y))
                pump(FRAME_FLOOR)
                val grew = foldHeight() - shut
                val before = pixels(scene.render(t))
                val opened = differing(closed, before)
                // Far enough that everything on screen is disposed several times over.
                repeat(AWAY_FRAMES) { move(AWAY_STEP); pump(1) }
                pump(FRAME_FLOOR)
                val moved = awayFromTop()
                val away = differing(before, pixels(scene.render(t)))
                repeat(AWAY_FRAMES) { move(-AWAY_STEP); pump(1) }
                pump(FRAME_FLOOR)
                val after = pixels(scene.render(t))
                val share = differing(before, after)
                println(
                    "%-15s the fold added %5d px and moved %5.1f%% of the page, scrolling away moved %5.1f%%, coming back differs by %7.3f%%"
                        .format(name, grew, opened * 100, away * 100, share * 100),
                )
                assertTrue(grew > FOLD_GROWTH, "$name: the click added $grew px to the layout, which is not a fold opening")
                assertTrue(moved > 0, "$name: the page never left the top, so nothing scrolled")
                assertTrue(share < MAX_DIFFERING, "$name: ${"%.2f".format(share * 100)}% of the page came back different")
            } finally {
                scene.close()
            }
        }
    }

    /** The share of pixels that differ between two frames of the same size. */
    private fun differing(a: IntArray, b: IntArray): Double =
        a.indices.count { a[it] != b[it] }.toDouble() / a.size

    /** Every pixel of a frame, for comparing one against another. */
    private fun pixels(frame: Image): IntArray = frame.use(Bitmap::makeFromImage).use { bmp ->
        val out = IntArray(bmp.width * bmp.height)
        var i = 0
        var y = 0
        while (y < bmp.height) {
            var x = 0
            while (x < bmp.width) {
                out[i++] = bmp.getColor(x, y)
                x++
            }
            y++
        }
        out.copyOf(i)
    }


    /**
     * The same prose, put on screen two ways: a text node for each paragraph, which is what the
     * renderer composes today, and one canvas that measures each paragraph and draws it.
     *
     * The second is the console's own answer, taken for the same reason: a node for every line
     * was more than the thread could carry. This is not a proposal, it is the ceiling. It says
     * what the composition machinery costs per paragraph over the text itself, so the worth of
     * writing the renderer that way can be judged from a number instead of a hunch.
     */
    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun `the same prose as text nodes and as one drawn canvas`() {
        val paragraphs = (1..BLOCKS).map {
            "Paragraph $it, of the length a description is written in, long enough to wrap at any width a page gives it and then some."
        }
        // The same paragraph sixty times, for the question the first two cannot answer on
        // their own: whether what is paid is per paragraph on screen, or per paragraph whose
        // text has not been laid out before.
        val oneText = List(BLOCKS) { paragraphs.first() }
        println("way                     slowest frame   per paragraph")
        // Warmed first and thrown away, in both shapes: the first composition in a process pays
        // for class loading and for code not yet compiled, and whichever way went first wore it.
        listOf(
            Triple(true, paragraphs, ""),
            Triple(false, paragraphs, ""),
            Triple(true, paragraphs, "a node per paragraph"),
            Triple(false, paragraphs, "one canvas, measured"),
            Triple(true, oneText, "nodes, one text over"),
            Triple(false, oneText, "canvas, one text over"),
        ).forEach { (nodes, paragraphs, name) ->
            val scene = TestScene(1100, 1600, density = Density(1f)) {
                NxThemed(Themes.default, dark = true) {
                    Box(Modifier.fillMaxSize().background(NxColor.page).padding(32.dp)) {
                        val style = TextStyle(color = NxInk.main, lineHeight = 1.5.em)
                        if (nodes) {
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                paragraphs.forEach { NxText(it, style = style) }
                            }
                        } else {
                            val measurer = rememberTextMeasurer()
                            Canvas(Modifier.fillMaxSize()) {
                                var y = 0f
                                paragraphs.forEach { text ->
                                    val layout = measurer.measure(
                                        text = text,
                                        style = style,
                                        constraints = Constraints(maxWidth = size.width.toInt()),
                                    )
                                    drawText(layout, topLeft = Offset(0f, y))
                                    y += layout.size.height + 14f
                                }
                            }
                        }
                    }
                }
            }
            var slowest = 0L
            try {
                var t = 0L
                repeat(FRAME_FLOOR) {
                    val started = System.nanoTime()
                    scene.render(t).close()
                    val ms = (System.nanoTime() - started) / 1_000_000
                    if (ms > slowest) slowest = ms
                    t += FRAME_NANOS
                    Thread.sleep(5)
                }
            } finally {
                scene.close()
            }
            if (name.isNotEmpty()) println("%-22s %13d %15.2f".format(name, slowest, slowest.toDouble() / BLOCKS))
        }
    }

    @Test
    fun `what each kind of block in a description costs`() {
        cost(body(1))
        println("kind                   blocks  nodes  slowest frame  ms per block")
        kinds.forEach { (name, block) ->
            val markdown = (1..BLOCKS).joinToString("\n\n") { block(it) }
            val cost = cost(markdown)
            println(
                "%-22s %7d %6d %14d %13.2f".format(
                    name,
                    BLOCKS,
                    cost.nodes,
                    cost.slowestFrameMs,
                    cost.slowestFrameMs.toDouble() / BLOCKS,
                ),
            )
        }
    }

    @Test
    fun `what a description costs the composition, by its size`() {
        // One scene first, whose numbers are thrown away: the first composition in a JVM
        // pays for class loading and for code not yet compiled, and that cost belongs to
        // the measurement of nothing.
        cost(body(1))
        println("sections  chars  nodes  md->html  jsoup  whole body  on screen only")
        val costs = listOf(1, 4, 16, 48, 150).flatMap { sections ->
            val markdown = body(sections)
            val all = cost(markdown, whole = true)
            val seen = cost(markdown, whole = false)
            println(
                "%8d %6d %6d %9d %6d %11d %15d".format(
                    sections,
                    all.markdownChars,
                    all.nodes,
                    all.htmlMs,
                    all.domMs,
                    all.slowestFrameMs,
                    seen.slowestFrameMs,
                ),
            )
            listOf(all, seen)
        }
        assertTrue(costs.all { it.nodes > 0 }, "a body was never parsed")
        // A page with prose on it clears a few percent of its ground. Without this the
        // table could print small numbers for a page that was never built at all.
        assertTrue(costs.all { it.ink > MIN_INK }, "a parsed body never reached the composition: $costs")
    }

    private companion object {
        /** Prose is mostly ground, so a page with text on it still clears a few percent. */
        const val MIN_INK = 0.02

        const val SETTLE_TIMEOUT_NANOS = 30_000_000_000L

        /** Frames pumped before the scene is believed when it says it wants nothing. */
        const val FRAME_FLOOR = 40

        /** Frames the scene must ask for nothing before the body is called settled. */
        const val QUIET_FRAMES = 8

        /** Frames of scrolling measured in each direction. */
        const val SCROLL_FRAMES = 120

        /** How far the description is moved per frame, which is a brisk drag at this size. */
        const val SCROLL_STEP = 100f

        /** How far a frame is moved when the point is only to leave and come back. */
        const val AWAY_STEP = 400f

        /** Frames of that step, each way. */
        const val AWAY_FRAMES = 40

        /** Pixels that may differ between the same page shown twice, for rounding in the raster. */
        const val MAX_DIFFERING = 0.001

        /**
         * Pixels an opened fold must add to the layout. The twenty folded paragraphs measure about
         * 670 of them, and a click that missed or that only lit the header up adds none, so there
         * is nothing in between for a floor to tell apart. It sits low on purpose: how tall a line
         * of prose is belongs to the platform's text metrics, and this is not a measurement of it.
         */
        const val FOLD_GROWTH = 200

        /** Where the fold's own header is, which is the first thing in the document. */
        const val FOLD_X = 200f
        const val FOLD_Y = 50f

        /** How many blocks of one kind a body is built of, for the cost of that kind. */
        const val BLOCKS = 60

        /** One red pixel, so a picture costs what a picture costs and nothing is fetched. */
        const val RED_PIXEL =
            "data:image/gif;base64,R0lGODlhAQABAIAAAP8AAAAAACwAAAAAAQABAAACAkQBADs="
    }
}
