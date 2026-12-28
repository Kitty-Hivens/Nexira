package dev.hivens.ui.nx

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.hivens.toolkit.compose.TestScene
import org.jetbrains.skia.Bitmap
import org.junit.jupiter.api.Tag
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A mark drawn off screen: a compile says nothing of a path read as text. */
@Tag("integration")
class MarkPainterTest {

    /** An upright bar in the left half of the square, a tenth of it wide, with the pixels its red colour reached. */
    private fun drawn(heavier: Float): Bitmap {
        val scene = TestScene(100, 100, density = Density(1f)) {
            Image(rememberMarkPainter("M20 10l10 0l0 80l-10 0z", side = 100f, heavier = heavier), null, Modifier.size(100.dp), colorFilter = ColorFilter.tint(Color.Red))
        }
        return scene.use { Bitmap.makeFromImage(it.render()) }
    }

    private fun Bitmap.red(x: Int, y: Int): Boolean = getColor(x, y).let { (it shr 16 and 0xFF) > 200 && (it shr 8 and 0xFF) < 60 && (it ushr 24) > 200 }

    @Test
    fun `it is drawn where its path lies, in the colour of the tint`() {
        val plain = drawn(heavier = 0f)
        assertTrue(plain.red(25, 15) && plain.red(25, 85))
        assertFalse(plain.red(25, 5) || plain.red(15, 50) || plain.red(35, 50) || plain.red(75, 50))
    }

    @Test
    fun `a heavier one is drawn that much past its lines`() {
        val heavy = drawn(heavier = 8f)
        assertTrue(heavy.red(17, 50) && heavy.red(32, 50), "half of it on either side of the edge")
        assertFalse(heavy.red(14, 50) || heavy.red(36, 50))
    }
}
