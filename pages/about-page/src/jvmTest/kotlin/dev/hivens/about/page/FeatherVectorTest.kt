package dev.hivens.about.page

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import dev.hivens.about.page.generated.resources.Res
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageVector
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import org.junit.jupiter.api.Tag
import kotlin.test.assertTrue

/**
 * The feather the About page draws, read from its vector resource and drawn off screen.
 *
 * The resource carries the SVG's own transform as a group that moves it down and flips it, and only a draw shows
 * whether that is read as meant: a compile says nothing about a vector. The tip of the quill is at the top left of the
 * drawing and the shaft at the bottom right, so a feather drawn upside down or not at all fails here.
 *
 * The vector is read and decoded before the scene is built, rather than through the loader the page draws it with, which
 * reads in the background: on a slow machine the frames went by before the resource arrived and the picture was empty.
 */
@Tag("integration")
@OptIn(ExperimentalResourceApi::class)
class FeatherVectorTest {

    @Test
    fun `the feather draws the right way up in the colour it is given`() {
        val size = 128
        val density = Density(1f)
        val feather = runBlocking { Res.readBytes("drawable/feather.xml") }.decodeToImageVector(density)
        val scene = ImageComposeScene(size, size, density = density) {
            Image(rememberVectorPainter(feather), null, Modifier.size(size.dp), colorFilter = ColorFilter.tint(Color.Red))
        }
        val image = scene.render()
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
