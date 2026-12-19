package dev.hivens.bench

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import dev.hivens.village.VillageSource
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.time.LocalDateTime
import javax.swing.SwingUtilities
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

/** The new interface drawn off screen on the shapes of screen people have, by night and by day, to look at. */
@Tag("integration")
class ShapesOfScreenTest {

    private fun shoot(name: String, width: Int, height: Int, at: LocalDateTime, open: String = "none") {
        VillageSource.clock = { at }
        var png: ByteArray? = null
        SwingUtilities.invokeAndWait {
            val scene = ImageComposeScene(width, height, density = Density(1f)) { Bench({ at }, still = true, openAtStart = open) }
            try {
                var t = 0L
                // The village paints off the drawing thread, so frames are drawn until it lands.
                repeat(50) { scene.render(t).close(); t += 16_000_000L; Thread.sleep(20) }
                png = scene.render(t).encodeToData(EncodedImageFormat.PNG)?.bytes
            } finally {
                scene.close()
            }
        }
        File("build/render").mkdirs()
        File("build/render/bench-$name.png").writeBytes(checkNotNull(png))
        assertTrue(png!!.size > 10_000)
    }

    @Test
    fun `the interface on wide, ordinary and square screens`() {
        val night = LocalDateTime.of(2026, 12, 2, 23, 30)
        val day = LocalDateTime.of(2026, 12, 2, 11, 30)
        for ((name, w, h) in listOf(Triple("21x9", 2520, 1080), Triple("16x9", 1920, 1080), Triple("4x3", 1440, 1080))) {
            shoot("night-$name", w, h, night)
            shoot("day-$name", w, h, day)
        }
    }

    @Test
    fun `the catalogue opened as a book`() {
        shoot("book", 1920, 1080, LocalDateTime.of(2026, 12, 2, 23, 30), open = "catalogue")
    }
}
