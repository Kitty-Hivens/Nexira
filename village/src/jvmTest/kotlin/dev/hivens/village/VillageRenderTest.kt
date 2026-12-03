package dev.hivens.village

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import org.jetbrains.skia.Image
import org.jetbrains.skia.Bitmap
import kotlin.test.assertEquals
import androidx.compose.ui.unit.Density
import androidx.compose.ui.Modifier
import dev.hivens.background.api.BackgroundFrame
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.time.LocalDateTime
import javax.swing.SwingUtilities
import kotlin.test.Test
import kotlin.test.assertTrue

/** The village drawn off screen at several moments, written to `build/render` to be looked at. */
class VillageRenderTest {

    private fun shoot(name: String, at: LocalDateTime) {
        var out: ByteArray? = null
        SwingUtilities.invokeAndWait {
            val scene = ImageComposeScene(1920, 1080, density = Density(1f)) {
                VillageScene(BackgroundFrame(still = true), Modifier) { at }
            }
            try {
                var t = 0L
                // The painting runs off the drawing thread, so frames are drawn until it lands.
                repeat(40) { scene.render(t).close(); t += 16_000_000L; Thread.sleep(20) }
                out = scene.render(t).encodeToData(EncodedImageFormat.PNG)?.bytes
            } finally {
                scene.close()
            }
        }
        val png = checkNotNull(out)
        File("build/render").mkdirs()
        File("build/render/village-$name.png").writeBytes(png)
        assertTrue(png.size > 10_000, "the scene drew something for $name")
    }

    @Test
    fun `the village through a day`() {
        shoot("summer-noon", LocalDateTime.of(2026, 7, 1, 13, 0))
        shoot("summer-dusk", LocalDateTime.of(2026, 7, 1, 19, 40))
        shoot("summer-night", LocalDateTime.of(2026, 7, 2, 0, 30))
        shoot("winter-dusk", LocalDateTime.of(2026, 12, 1, 19, 40))
        shoot("winter-night", LocalDateTime.of(2026, 12, 2, 1, 0))
        shoot("winter-morning", LocalDateTime.of(2026, 12, 2, 8, 30))
        shoot("winter-noon", LocalDateTime.of(2026, 12, 2, 12, 30))
        shoot("new-year-eve", LocalDateTime.of(2026, 12, 31, 23, 0))
    }

    /** Where the sun's bright core is in a rendered frame: the middle of its whitest pixels in the sky. */
    private fun sunIn(image: Image): Offset? {
        val bitmap = Bitmap.makeFromImage(image)
        var sx = 0L
        var sy = 0L
        var n = 0
        for (y in 0 until image.height * 2 / 3 step 2) for (x in 0 until image.width step 2) {
            val c = bitmap.getColor(x, y)
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            if (r > 250 && g > 245 && b > 225) { sx += x; sy += y; n++ }
        }
        return if (n < 20) null else Offset(sx / n.toFloat(), sy / n.toFloat())
    }

    @Test
    fun `the sun taken in hand moves where it is dragged`() {
        val noon = LocalDateTime.of(2026, 7, 1, 13, 0)
        var before: Offset? = null
        var dragged: Offset? = null
        SwingUtilities.invokeAndWait {
            val scene = ImageComposeScene(1920, 1080, density = Density(1f)) {
                VillageScene(BackgroundFrame(still = true), Modifier) { noon }
            }
            try {
                var t = 0L
                fun settle(): Image {
                    repeat(30) { scene.render(t).close(); t += 16_000_000L; Thread.sleep(20) }
                    return scene.render(t)
                }
                before = sunIn(settle())
                val from = checkNotNull(before) { "a sun at noon" }
                scene.sendPointerEvent(PointerEventType.Press, from)
                var x = from.x
                repeat(20) { x -= 30f; scene.sendPointerEvent(PointerEventType.Move, Offset(x, from.y)); scene.render(t).close(); t += 16_000_000L }
                dragged = sunIn(settle())
                scene.sendPointerEvent(PointerEventType.Release, Offset(x, from.y))
            } finally {
                scene.close()
            }
        }
        val start = checkNotNull(before)
        val end = checkNotNull(dragged) { "the sun is still drawn while held" }
        assertTrue(start.x - end.x > 400f, "dragged 600 px left, the sun went from ${start.x} to ${end.x}")
        assertEquals(true, end.y > 0f)
    }
}
