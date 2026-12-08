package dev.hivens.rich.text

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.hivens.themes.Themes
import dev.hivens.ui.FRAME_NANOS
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxThemed
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Image
import org.jsoup.Jsoup
import kotlin.test.Test
import kotlin.test.assertTrue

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

    private fun body(sections: Int): String = (1..sections).joinToString("\n\n") { section(it) }

    @OptIn(ExperimentalComposeUiApi::class)
    private fun cost(markdown: String): Cost {
        val htmlStart = System.nanoTime()
        val html = markdownToHtml(markdown)
        val htmlMs = (System.nanoTime() - htmlStart) / 1_000_000

        val domStart = System.nanoTime()
        val nodes = Jsoup.parse(html).body().select("*").size
        val domMs = (System.nanoTime() - domStart) / 1_000_000

        val scene = ImageComposeScene(1100, 1600, density = Density(1f)) {
            NxThemed(Themes.default, dark = true) {
                Box(Modifier.fillMaxSize().background(NxColor.page)) {
                    Box(Modifier.verticalScroll(rememberScrollState()).padding(32.dp)) {
                        MarkdownHtml(markdown = markdown, modifier = Modifier.fillMaxWidth(), onLink = {})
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
            // A floor on the frames, because a parse that has not landed yet leaves a
            // scene with nothing to ask for, which is indistinguishable from a settled
            // one. The floor is far longer than any parse here takes.
            while (frames < FRAME_FLOOR || (quiet < QUIET_FRAMES && System.nanoTime() < deadline)) {
                val started = System.nanoTime()
                val frame = scene.render(frameNanos)
                val ms = (System.nanoTime() - started) / 1_000_000
                if (ms > slowestMs) slowestMs = ms
                frames += 1
                quiet = if (scene.hasInvalidations()) 0 else quiet + 1
                frame.close()
                frameNanos += FRAME_NANOS
                Thread.sleep(5)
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
    private fun inkFraction(frame: Image): Double {
        val bmp = Bitmap.makeFromImage(frame)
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
        return ink.toDouble() / sampled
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
        println("sections  chars  html  nodes  md->html  jsoup  slowest frame  frames    ink")
        val costs = listOf(1, 4, 16, 48).map { sections ->
            val cost = cost(body(sections))
            println(
                "%8d %6d %5d %6d %9d %6d %14d %7d %6.3f".format(
                    sections,
                    cost.markdownChars,
                    cost.htmlChars,
                    cost.nodes,
                    cost.htmlMs,
                    cost.domMs,
                    cost.slowestFrameMs,
                    cost.frames,
                    cost.ink,
                ),
            )
            cost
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

        /** How many blocks of one kind a body is built of, for the cost of that kind. */
        const val BLOCKS = 60

        /** One red pixel, so a picture costs what a picture costs and nothing is fetched. */
        const val RED_PIXEL =
            "data:image/gif;base64,R0lGODlhAQABAIAAAP8AAAAAACwAAAAAAQABAAACAkQBADs="
    }
}
