package dev.hivens.ui.skin3d

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.Density
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

/** A figure kept as a picture looks as the one drawn anew does, and gives way to it the moment anything changes. */
@Tag("integration")
class StillFigureTest {

    private val skin: ImageBitmap = Random(7).nextBytes(64 * 64 * 4).let { bytes ->
        for (i in 3 until bytes.size step 4) bytes[i] = -1
        Image.makeRaster(ImageInfo.makeN32(64, 64, ColorAlphaType.UNPREMUL), bytes, 64 * 4).toComposeImageBitmap()
    }

    private class Shown(val scene: ImageComposeScene) {
        private var time = 0L
        fun frame(): ByteArray {
            time += 16_000_000L
            return Bitmap.makeFromImage(scene.render(time)).readPixels()!!
        }

        /** Long enough for the picture to be made and shown. */
        fun rest(): ByteArray {
            repeat(60) { frame(); Thread.sleep(16) }
            return frame()
        }
    }

    private fun shown(state: SkinViewState, kept: Boolean) = Shown(
        ImageComposeScene(161, 203, density = Density(1f)) {
            SkinView3D(
                skin, Color.Magenta, moves = true, Modifier.fillMaxSize(), interactive = false, autoSpin = false,
                framing = SkinFraming.Bust, state = state, kept = kept,
            )
        },
    )

    private fun standing() = SkinViewState(initialYaw = 0.42f, initialPitch = 0.06f)

    private fun furthest(a: ByteArray, b: ByteArray) = a.indices.maxOf { abs((a[it].toInt() and 255) - (b[it].toInt() and 255)) }

    @Test
    fun `the picture is the figure`() {
        val live = shown(standing(), kept = false)
        val state = standing()
        val kept = shown(state, kept = true)
        val drawn = live.rest()
        assertTrue(drawn.any { it != 0.toByte() }, "nothing was drawn at all")
        // One step of rounding, since the picture is blended onto the window and the figure is drawn into it.
        assertTrue(furthest(drawn, kept.rest()) <= 1, "the picture differs from the figure by ${furthest(drawn, kept.frame())}")
        assertTrue(state.pictured, "the figure was drawn anew and no picture of it kept")
        live.scene.close()
        kept.scene.close()
    }

    @Test
    fun `a kept figure turns at once`() {
        val state = standing()
        val kept = shown(state, kept = true)
        val before = kept.rest()
        state.yaw = 1.4f
        val turned = kept.frame()
        assertFalse(state.pictured)
        assertFalse(before.contentEquals(turned), "the picture stayed while the figure turned")
        val live = shown(SkinViewState(initialYaw = 1.4f, initialPitch = 0.06f), kept = false)
        live.frame()
        assertContentEquals(live.frame(), turned)
        assertTrue(furthest(turned, kept.rest()) <= 1, "the second picture is not of the turned figure")
        kept.scene.close()
        live.scene.close()
    }
}
