package dev.hivens.ui.scene3d

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.unit.Density
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

/**
 * A frame's pixels live outside the Java heap, and what the collector sees of them is an object of a few bytes. Left
 * to it, an animated figure piled up over a gigabyte in a minute while the heap stayed as good as empty, so a frame
 * is let go of by whoever replaces it.
 */
@Tag("integration")
@OptIn(ExperimentalComposeUiApi::class)
class FrameReleaseTest {

    @Test
    fun `a frame is whole until it is released, and holds nothing after`() {
        val image = ArgbImage(2, 1)
        val frame = image.toImageBitmap(intArrayOf(0xFFFF0000.toInt(), 0xFF0000FF.toInt()))
        assertEquals(0xFFFF0000.toInt(), frame.asSkiaBitmap().getColor(0, 0))
        assertEquals(0xFF0000FF.toInt(), frame.asSkiaBitmap().getColor(1, 0))
        assertFalse(frame.asSkiaBitmap().isClosed)
        image.release(frame)
        assertTrue(frame.asSkiaBitmap().isClosed)
    }

    @Test
    fun `a view that keeps turning keeps drawing while the frames behind it are released`() {
        val state = Scene3DState()
        val scene = ImageComposeScene(400, 600, density = Density(1f)) {
            Scene3DView(state, Modifier.fillMaxSize(), cameraFor = { w, h -> OrthoCamera(state.cameraYaw, 0f, 10f, w / 2f, h / 2f) })
        }
        try {
            repeat(TURNS) {
                state.cameraYaw = it * 0.01f
                scene.render(it * 16_000_000L).close()
                Thread.sleep(2)
            }
        } finally {
            scene.close()
        }
        System.getProperty("nexira.probe.rss")?.let { println("RSS " + java.io.File("/proc/self/status").readLines().first { l -> l.startsWith("VmRSS") }) }
    }

    private companion object {
        val TURNS: Int = System.getProperty("nexira.probe.rss")?.toInt() ?: 60
    }
}
