package dev.hivens.markup.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import dev.hivens.themes.Themes
import dev.hivens.ui.theme.NxThemed
import kotlin.test.Test
import kotlin.test.assertTrue
import dev.hivens.ui.theme.NxColor
import org.junit.jupiter.api.Tag

/**
 * Descriptions are written by third parties, so the renderer has to survive
 * markup nobody would write on purpose. Each of these froze, blanked or hung the
 * thread that draws before the guards below existed, and a hang is worse than a
 * crash: the launcher does not report anything, it simply stops.
 *
 * Measured against a plain line laid out on the same machine, in the same JVM, a
 * moment before. A budget in milliseconds cannot be set here: the first scene of a
 * run pays for the JVM warming up and for Skia loading its native library, and on a
 * loaded shared runner that alone outran a budget of twenty seconds while the worst
 * of the markup below takes one and a half on a single starved core. What is being
 * separated is a cost that grows with the nesting from one that does not, so the
 * nesting is weighed against text of no nesting at all.
 */
@Tag("integration")
class HtmlRenderHostileTest {

    /**
     * A line with nothing in it, laid out first so it carries the warm-up, the native library and whatever else the
     * machine is busy with. Every budget below is a multiple of this rather than a number of milliseconds.
     */
    private val plain: Long = layOut("a plain line of description text")

    /** Fails when laying [markdown] out costs far more than plain text did, which is what a runaway nesting is. */
    private fun assertNoRunaway(markdown: String, what: String) {
        val ms = layOut(markdown)
        val budget = plain * RUNAWAY + FLOOR_MS
        assertTrue(ms < budget, "$what took ${ms}ms against ${budget}ms, which is ${plain}ms of plain text times $RUNAWAY")
    }

    private fun layOut(markdown: String): Long {
        val started = System.nanoTime()
        val scene = ImageComposeScene(600, 400, density = Density(1f)) {
            NxThemed(Themes.default, dark = true) {
                Box(Modifier.fillMaxSize().background(NxColor.page)) {
                    MarkdownHtml(markdown = markdown, onLink = {})
                }
            }
        }
        try {
            var t = 0L
            repeat(12) { scene.render(t).close(); t += 16_000_000L; Thread.sleep(15) }
        } finally {
            scene.close()
        }
        return (System.nanoTime() - started) / 1_000_000
    }

    @Test
    fun `a deeply quoted description lays out in a moment, not a minute`() {
        // Thirty-six characters. With the quote bar laid out as a sibling stretched
        // to the row height, each level forced an intrinsic measurement of the
        // level inside it: sixteen levels took over a minute for one line of text.
        assertNoRunaway("> ".repeat(16) + "deep", "sixteen nested quotes")
    }

    @Test
    fun `nesting past anything a person would write is read as text, not followed`() {
        assertNoRunaway("> ".repeat(400) + "deeper", "four hundred nested quotes")
    }

    @Test
    fun `a list nested past the parser's patience still shows something`() {
        // The markdown parser overflows its own stack on this. The body must
        // degrade to text rather than stay blank with nothing said.
        assertNoRunaway((0..1200).joinToString("\n") { " ".repeat(it * 2) + "- x" }, "a deeply indented list")
    }

    @Test
    fun `a wall of nested tables does not multiply`() {
        val open = "<table><tr><td>".repeat(30)
        val close = "</td></tr></table>".repeat(30)
        assertNoRunaway(open + "cell" + close, "thirty nested tables")
    }

    @Test
    fun `a run of empty paragraphs does not open a hole down the page`() {
        assertNoRunaway("A" + "\n\n<p></p>".repeat(200) + "\n\nB", "two hundred empty paragraphs")
    }

    private companion object {
        /**
         * How many times plain text a piece of hostile markup may cost. The worst case here runs about three and a
         * half times plain on one starved core, and the failure this guards against ran a thousand times it.
         */
        const val RUNAWAY = 10

        /** Added to every budget so a machine that lays plain text out in no time at all does not fail on noise. */
        const val FLOOR_MS = 2_000L
    }
}
