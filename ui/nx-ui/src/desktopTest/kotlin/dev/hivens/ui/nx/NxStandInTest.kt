package dev.hivens.ui.nx

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import dev.hivens.toolkit.compose.TestScene
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxThemed
import dev.hivens.ui.theme.TestTheme
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

@Tag("integration")
class NxStandInTest {

    private fun draw(shape: GhostShape, height: Int, words: StandInWords? = null): Bitmap {
        val scene = TestScene(width = 900, height = height, density = Density(1f)) {
            NxThemed(TestTheme, dark = true) {
                Box(Modifier.fillMaxSize().background(NxColor.page)) { NxStandIn(shape, Modifier.fillMaxSize(), words) }
            }
        }
        return try {
            Bitmap.makeFromImage(scene.render())
        } finally {
            scene.close()
        }
    }

    private fun Bitmap.bare(y: Int): Boolean = (0 until width).all { getColor(it, y) == getColor(0, 0) }

    @Test
    fun `a pane too low for one more ghost leaves the rest bare and does not cut one`() {
        for (shape in GhostShape.entries) {
            val step = (shape.height + shape.gap).value.toInt()
            // Room for two and all but a pixel of the third.
            val drawn = draw(shape, height = 32 + step * 3 - shape.gap.value.toInt() - 1)
            assertTrue((16 until 16 + step * 2).any { !drawn.bare(it) }, "$shape draws nothing")
            assertTrue((16 + step * 2 until drawn.height).all { drawn.bare(it) }, "$shape cuts a ghost at the edge")
        }
    }

    @Test
    fun `the words take the place of the first ghost and leave the shape under them`() {
        val words = StandInWords(NxIcon.Warning, "Could not load", "The server did not answer.", "Try again")
        for (shape in GhostShape.entries) {
            val drawn = draw(shape, height = 700, words)
            val under = 16 + 96 + shape.gap.value.toInt()
            assertTrue((under until under + shape.height.value.toInt()).any { !drawn.bare(it) }, "$shape is not under its words")
        }
        // No room for a single ghost: the words are still said.
        val low = draw(GhostShape.Card, height = 128, words)
        assertTrue((16 until 100).any { !low.bare(it) })
    }
}
