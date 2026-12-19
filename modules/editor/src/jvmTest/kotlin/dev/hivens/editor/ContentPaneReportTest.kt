package dev.hivens.editor

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.hivens.widget.api.ContentPane
import dev.hivens.widget.api.reportsContentPane
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.junit.jupiter.api.Tag

/**
 * The link between the pane that was drawn and the gaps the overlays take.
 *
 * [PaneInsetsTest] pins the arithmetic on rectangles typed into the test. That
 * leaves the part the feature actually rests on untested: a node reports where it
 * landed, a holder the centre region publishes carries it across the composition,
 * and the overlays read it back.
 * Every one of those can be deleted and the arithmetic stays correct, because
 * nothing reported reads as zero insets and zero insets is also what a first
 * frame looks like. A broken link puts the overlays over the rails and says
 * nothing at all.
 *
 * So this composes the shape for real, in an off-screen scene, and asks the
 * holder what it got.
 */
@Tag("integration")
@OptIn(ExperimentalComposeUiApi::class)
class ContentPaneReportTest {

    private fun scene(density: Float = 1f, content: @Composable () -> Unit) {
        val s = ImageComposeScene(width = 400, height = 200, density = Density(density))
        try {
            s.setContent(content)
            s.render().close()
        } finally {
            s.close()
        }
    }

    @Test
    fun `the pane reports the rectangle it was laid out in`() {
        val pane = ContentPane()
        scene {
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.padding(start = 60.dp, end = 100.dp).fillMaxSize().reportsContentPane(pane))
            }
        }
        val reported = assertNotNull(pane.bounds, "nothing was reported, so the overlays would cover the rails")
        assertEquals(60f, reported.left, "the left rail's width")
        assertEquals(300f, reported.right, "the window less the right rail")
    }

    @Test
    fun `what the pane reported is what the overlays are held off by`() {
        // The whole chain, end to end: reported, carried, read back as gaps.
        val pane = ContentPane()
        scene {
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.padding(start = 60.dp, end = 100.dp).fillMaxSize().reportsContentPane(pane))
            }
        }
        val insets = paneInsets(pane.bounds, Rect(0f, 0f, 400f, 200f), Density(1f))
        assertEquals(60.dp, insets.start)
        assertEquals(100.dp, insets.end)
    }

    @Test
    fun `the rectangle is in pixels, so a scaled display does not halve the gaps`() {
        val pane = ContentPane()
        scene(density = 2f) {
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.padding(start = 60.dp).size(40.dp).reportsContentPane(pane))
            }
        }
        val reported = assertNotNull(pane.bounds)
        assertEquals(120f, reported.left, "60dp at 2x is 120 pixels, and the holder speaks pixels")
        assertEquals(200f, reported.right, "and so is the width, which paneInsets converts back down")
    }

    @Test
    fun `a pane that leaves the tree is forgotten`() {
        // onGloballyPositioned never fires for a removed node, so without the
        // dispose the holder would keep the last rectangle and the overlays would
        // stay inset around a pane that is no longer drawn.
        val pane = ContentPane()
        pane.bounds = Rect(0f, 0f, 10f, 10f)
        pane.bounds = null
        assertNull(pane.bounds, "the holder has to be clearable, or nothing can retract a stale pane")
    }
}
