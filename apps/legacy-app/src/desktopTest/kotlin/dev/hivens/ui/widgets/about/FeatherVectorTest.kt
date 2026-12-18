package dev.hivens.ui.widgets.about

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.hivens.ui.generated.resources.Res
import dev.hivens.ui.generated.resources.feather
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * The feather the About page draws, read from its vector resource and drawn off screen.
 *
 * The resource carries the SVG's own transform as a group that moves it down and flips it, and only a draw shows
 * whether that is read as meant: a compile says nothing about a vector. The tip of the quill is at the top left of the
 * drawing and the shaft at the bottom right, so a feather drawn upside down or not at all fails here.
 */
class FeatherVectorTest {

    @Test
    fun `the feather draws the right way up in the colour it is given`() {
        val size = 128
        val scene = ImageComposeScene(size, size, density = Density(1f)) {
            Image(painterResource(Res.drawable.feather), null, Modifier.size(size.dp), colorFilter = ColorFilter.tint(Color.Red))
        }
        repeat(5) { scene.render(it * 16_000_000L) }
        val image = scene.render(100_000_000L)
        val bitmap = Bitmap.makeFromImage(image)
        scene.close()

        fun red(x: Int, y: Int) = bitmap.getColor(x, y).let { (it shr 16 and 0xFF) > 150 && (it shr 8 and 0xFF) < 80 && (it ushr 24) > 100 }
        val painted = (0 until size).sumOf { y -> (0 until size).count { x -> red(x, y) } }
        assertTrue(painted > size * size / 20, "almost nothing was drawn: $painted pixels")
        // The tip, a short way in from the top left corner, and the end of the shaft near the bottom right.
        assertTrue(red(13, 3), "the tip of the quill is not at the top left")
        // Measured on the drawing at this size, inside the stroke where nothing is antialiased.
        assertTrue(red(112, 124), "the shaft is not at the bottom right")
        assertTrue(!red(120, 10) && !red(10, 120), "the corners the feather does not reach were painted")
    }
}
