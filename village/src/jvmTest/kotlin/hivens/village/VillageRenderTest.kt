package hivens.village

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.Modifier
import hivens.background.api.BackgroundFrame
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
}
