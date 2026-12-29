package dev.hivens.ui.nx

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hivens.themes.Themes
import dev.hivens.toolkit.compose.TestScene
import dev.hivens.ui.settle
import dev.hivens.ui.theme.NxThemed
import org.jetbrains.skia.Bitmap
import org.junit.jupiter.api.Tag
import kotlin.test.Test
import kotlin.test.assertTrue

/** How far a slider's track reaches in its row, read off the picture. */
@Tag("integration")
class NxSliderWidthTest {

    /** The last column anything of the track is drawn in, at the end of the range, where the knob stands. */
    private fun reach(maxTrackWidth: Dp): Int {
        val scene = TestScene(WIDTH, 80, density = Density(1f)) {
            NxThemed(Themes.default, dark = true) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    // Nothing in the header, so what is found is the track.
                    NxSlider("", value = 1f, range = 0f..1f, valueText = "", onValueChange = {}, maxTrackWidth = maxTrackWidth)
                }
            }
        }
        try {
            val picture = Bitmap.makeFromImage(scene.render(scene.settle(8)))
            return (WIDTH - 1 downTo 0).first { x -> (0 until 80).any { y -> picture.getColor(x, y) and 0xFFFFFF != 0 } }
        } finally {
            scene.close()
        }
    }

    @Test
    fun `a track ends where its row does, and sooner only where the caller says so`() {
        assertTrue(reach(Dp.Unspecified) > WIDTH - 20, "the track fills its row")
        assertTrue(reach(300.dp) in 280..300, "the track keeps to the cap")
    }

    private companion object {
        const val WIDTH = 900
    }
}
