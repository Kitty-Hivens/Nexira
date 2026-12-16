package dev.hivens.village

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import dev.hivens.background.api.BackgroundFrame
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.time.LocalDateTime
import javax.swing.SwingUtilities
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

/** Snowballs thrown in winter, what they do to the walker, and snow kicked at them. */
@Tag("integration")
class SnowballTest {

    private val width = 440
    private val height = 228
    private val noon = LocalDateTime.of(2026, 12, 2, 12, 0)
    private val dt = 1f / 30f

    private fun world(at: LocalDateTime = noon): World {
        val light = Light.at(at)
        return World(VillageArt(width, height, light).paint(), light)
    }

    /** Steps [world] up to [seconds], stopping early once [until] holds, and returns what the snow did on the way. */
    private fun run(world: World, seconds: Float, until: () -> Boolean = { false }): List<SnowSim.Kind> {
        val heard = ArrayList<SnowSim.Kind>()
        var t = 0f
        while (t < seconds && !until()) {
            world.step(dt, null, noon)
            world.snow?.let { snow -> snow.heard.forEach { heard += it.kind }; snow.heard.clear() }
            t += dt
        }
        return heard
    }

    @Test
    fun `there is nothing to make a snowball of in summer`() {
        assertNull(world(LocalDateTime.of(2026, 7, 2, 12, 0)).scoop(Offset(100f, 100f)))
    }

    @Test
    fun `a snowball at the walker knocks them over, and they get up and fetch their hat`() {
        val world = world()
        val w = assertNotNull(world.walker)
        val ball = assertNotNull(world.scoop(Offset(w.x - 20f, w.ground - 4f)))
        world.throwBall(ball, 110f, -6f)
        val heard = run(world, 1f) { w.down > 0f }
        assertTrue(w.down > 0f, "knocked down")
        assertEquals(1, w.fellTo, "the way the ball was going")
        assertTrue(world.snowballs.isEmpty(), "the ball burst on them")
        val hat = assertNotNull(w.hat, "their hat came off")
        run(world, 0.1f)
        assertTrue(SnowSim.Kind.Thrown in heard, "the throw is heard: $heard")
        assertTrue(SnowSim.Kind.Knocked in world.snow!!.heard.map { it.kind } + heard, "and the knock")
        run(world, 3f)
        assertTrue(hat.lying, "the hat came down in the snow")
        assertEquals(0f, w.down.coerceAtLeast(0f), "up again")
        run(world, 12f) { w.hat == null }
        assertNull(w.hat, "they picked it up")
        val x = w.x
        run(world, 5f)
        assertTrue(w.x != x, "and walk on")
    }

    @Test
    fun `a snowball that misses bursts on the ground and leaves a little snow there`() {
        val world = world()
        val w = assertNotNull(world.walker)
        val x = if (w.x > width / 2) 40 else width - 40
        val snow = assertNotNull(world.snow)
        val before = snow.pack[Depth.MID][x]
        val ball = assertNotNull(world.scoop(Offset(x.toFloat(), snow.surface(Depth.MID, x) - 30f)))
        world.throwBall(ball, 0f, 0f)
        val heard = run(world, 2f) { world.snowballs.isEmpty() }
        assertTrue(world.snowballs.isEmpty())
        assertTrue(SnowSim.Kind.Splat in heard, "the burst is heard: $heard")
        assertTrue(snow.pack[Depth.MID][x] > before, "snow left where it burst")
        assertTrue(snow.grains.any { it.depth == Depth.MID }, "and grains thrown up")
    }

    @Test
    fun `snow swept hard at the walker knocks them over too`() {
        val world = world()
        val w = assertNotNull(world.walker)
        val snow = assertNotNull(world.snow)
        // Let snow lie first, so there is something to kick up.
        run(world, 90f)
        var t = 0f
        while (t < 6f && w.down <= 0f) {
            // Across the snow at their feet, from behind them towards them, over and over.
            val x = w.x - 10f + (t * 60f) % 10f
            val column = x.toInt()
            world.step(dt, SnowSim.Pointer(x, snow.surface(Depth.MID, column), 90f, 0f), noon)
            snow.heard.clear()
            t += dt
        }
        assertTrue(w.down > 0f, "knocked over by kicked snow within ${t}s")
    }

    @Test
    fun `a flick of the pointer throws a snowball on screen`() {
        val frames = ArrayList<ByteArray>()
        var knocked = false
        var at = Offset.Zero
        SwingUtilities.invokeAndWait {
            val stage = Stage()
            val scene = ImageComposeScene(960, 540, density = Density(1f)) {
                VillageScene(BackgroundFrame(), Modifier, stage) { noon }
            }
            try {
                var t = 0L
                fun frame(keep: Boolean) {
                    val image = scene.render(t)
                    t += 33_000_000L
                    if (keep) image.encodeToData(EncodedImageFormat.PNG)?.bytes?.let(frames::add)
                    image.close()
                }
                untilPainted(stage) { frame(false) }
                repeat(40) { frame(false) }
                val w = checkNotNull(stage.world?.walker)
                // The art is scaled two to one at this height, a margin of six art pixels cut off.
                val head = Offset((w.x - 6f) * 2f, (w.ground - 5f) * 2f)
                var ms = t / 1_000_000L
                at = head
                // Nearly level at their head from a little way off on the open side: the ball drops a pixel or two on the way.
                val from = head + Offset(70f, -4f)
                scene.sendPointerEvent(PointerEventType.Press, from, timeMillis = ms)
                repeat(4) { k ->
                    ms += 16
                    scene.sendPointerEvent(PointerEventType.Move, from + Offset(-10f, 1f) * (k + 1f), timeMillis = ms)
                }
                scene.sendPointerEvent(PointerEventType.Release, from + Offset(-40f, 4f), timeMillis = ms)
                repeat(150) {
                    frame(true)
                    if (w.down > 0f) knocked = true
                }
            } finally {
                scene.close()
            }
        }
        val dir = File("build/render/snowball").apply { deleteRecursively(); mkdirs() }
        frames.forEachIndexed { i, png -> File(dir, "throw-%03d.png".format(i)).writeBytes(png) }
        File(dir, "head.txt").writeText("${at.x.toInt()} ${at.y.toInt()}")
        assertTrue(knocked, "the throw knocked the walker over")
    }
}
