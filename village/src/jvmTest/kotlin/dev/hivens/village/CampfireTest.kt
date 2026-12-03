package dev.hivens.village

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import dev.hivens.background.api.BackgroundFrame
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.io.File
import java.time.LocalDateTime
import javax.swing.SwingUtilities
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The campfire: when it burns of itself, what a log does to it, the snow round it, and the walker who comes to it. */
class CampfireTest {

    private val width = 440
    private val height = 228

    private fun light(hour: Int, minute: Int = 0) = Light.at(LocalDateTime.of(2026, 12, 2, hour, minute))

    @Test
    fun `it burns through the evening, dies to embers in the small hours and is cold by day`() {
        assertEquals(0f, Campfire.scheduled(light(12)))
        assertEquals(1f, Campfire.scheduled(light(19, 30)))
        assertEquals(1f, Campfire.scheduled(light(23)))
        val late = Campfire.scheduled(light(2))
        assertTrue(late in 0.25f..0.9f, "dying down at two: $late")
        val embers = Campfire.scheduled(light(4))
        assertTrue(embers in 0.01f..0.25f, "embers at four: $embers")
        assertEquals(0f, Campfire.scheduled(light(7)))
    }

    @Test
    fun `a log flares it up with sparks, by day too, and it settles back over a few minutes`() {
        val noon = light(12)
        val fire = Campfire(200, 150, noon)
        val smoke = ArrayList<World.Puff>()
        fire.step(1f / 30f, noon, 0f, null, smoke)
        assertEquals(0f, fire.heat)
        fire.feed()
        assertEquals(1, fire.fed)
        repeat(15) { fire.step(1f / 30f, noon, 0f, null, smoke) }
        assertTrue(fire.sparks.size >= 18, "a burst of sparks within half a second: ${fire.sparks.size}")
        repeat(15) { fire.step(1f / 30f, noon, 0f, null, smoke) }
        assertTrue(fire.heat > 0.5f, "burning a second after: ${fire.heat}")
        repeat(30 * 60 * 6) { fire.step(1f / 30f, noon, 0f, null, smoke) }
        assertTrue(fire.heat < 0.05f, "nearly out six minutes on: ${fire.heat}")
        assertTrue(fire.sparks.isEmpty(), "every spark burnt out")
        fire.listened()
        assertEquals(0, fire.fed)
    }

    @Test
    fun `the village has a pit for it, the walker turns before it, and snow does not lie in it while it burns`() {
        val night = light(22)
        val world = World(VillageArt(width, height, night).paint(), night)
        val fire = assertNotNull(world.fire, "the village has room for a campfire")
        world.walker?.let { w -> assertTrue(fire.x !in w.path, "the walk ${w.path} goes round the fire at ${fire.x}") }
        val snow = assertNotNull(world.snow)
        repeat(30 * 120) { world.step(1f / 30f, null, LocalDateTime.of(2026, 12, 2, 22, 0)) }
        val inPit = (fire.x - 3..fire.x + 3).maxOf { snow.pack[Depth.MID][it] }
        val beside = (fire.x + 20..fire.x + 30).map { snow.pack[Depth.MID][it] }.average()
        assertTrue(inPit < 0.05f, "no snow lies in the burning pit: $inPit")
        assertTrue(beside > 0.2, "while it lies a little way off: $beside")
    }

    /** Orange and yellow pixels in a frame: how much fire shows. */
    private fun fireIn(image: Image): Int {
        val bitmap = Bitmap.makeFromImage(image)
        var n = 0
        for (y in image.height / 2 until image.height) for (x in 0 until image.width) {
            val c = bitmap.getColor(x, y)
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            if (r > 230 && g in 120..235 && b < 110) n++
        }
        return n
    }

    @Test
    fun `a press on the fire throws a log on, and the flames are seen to rise`() {
        val noon = LocalDateTime.of(2026, 12, 2, 12, 0)
        val frames = ArrayList<ByteArray>()
        var before = 0
        var after = 0
        SwingUtilities.invokeAndWait {
            val stage = Stage()
            val scene = ImageComposeScene(960, 540, density = Density(1f)) {
                VillageScene(BackgroundFrame(), Modifier, stage) { noon }
            }
            try {
                var t = 0L
                fun frame(): Image = scene.render(t).also { t += 33_000_000L }
                // The art is painted off the drawing thread, and until it is there the scene draws nothing and takes no
                // press. A runner short of cores takes longer than any fixed wait, so the frames run until it has come.
                val deadline = System.nanoTime() + 60_000_000_000L
                while (stage.world == null) {
                    check(System.nanoTime() < deadline) { "the village was never painted" }
                    frame().close()
                    Thread.sleep(20)
                }
                repeat(40) { frame().close() }
                before = frame().let { fireIn(it).also { _ -> it.close() } }
                // The pit's middle on screen: the art is scaled two to one at this height, a margin of six art pixels cut off.
                val layers = VillageArt(width = 960 / 2 + 12, height = 540 / 2, light = Light.at(noon)).paint()
                val pit = checkNotNull(layers.campfire)
                val at = Offset((pit.x - 6 + 0.5f) * 2f, (pit.y - 5f) * 2f)
                scene.sendPointerEvent(PointerEventType.Press, at)
                scene.sendPointerEvent(PointerEventType.Release, at)
                repeat(45) {
                    val image = frame()
                    if (it in 3..8) after = maxOf(after, fireIn(image))
                    image.encodeToData(EncodedImageFormat.PNG)?.bytes?.let(frames::add)
                    image.close()
                }
            } finally {
                scene.close()
            }
        }
        val dir = File("build/render/campfire").apply { deleteRecursively(); mkdirs() }
        frames.forEachIndexed { i, png -> File(dir, "fed-%02d.png".format(i)).writeBytes(png) }
        assertTrue(before < 4, "cold at noon before the log: $before")
        assertTrue(after > 20, "burning just after it: $after")
        assertTrue(abs(after - before) > 20)
    }
}
