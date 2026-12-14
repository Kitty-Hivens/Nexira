package dev.hivens.village

import java.time.LocalDateTime
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The walker's round: along the path, in at a door, out again. */
class WalkerTest {

    @Test
    fun `at a door the walker goes in, stays a while and comes out to walk back`() {
        val at = LocalDateTime.of(2026, 12, 2, 12, 0)
        val light = Light.at(at)
        val layers = VillageArt(440, 228, light).paint()
        val world = World(layers, light)
        val w = assertNotNull(world.walker)
        assertTrue(layers.doors.any { abs(it.x + 0.5f - w.path.first) <= 1.5f || abs(it.x + 0.5f - w.path.last) <= 1.5f }, "the path ends at a door")
        val dt = 1f / 30f
        var t = 0f
        var opened = false
        while (t < 180f && !w.inside) {
            world.step(dt, null, at)
            if (world.openDoor != null) opened = true
            t += dt
        }
        assertTrue(w.inside, "in at a door within three minutes")
        assertTrue(opened, "the door opened for them")
        val door = assertNotNull(w.visiting)
        repeat(15) { world.step(dt, null, at) }
        t += 0.5f
        assertTrue(w.inside && world.openDoor == null, "and shut behind them")
        var outAgain = false
        while (t < 240f && w.visiting != null) {
            world.step(dt, null, at)
            if (!w.inside && world.openDoor == door) outAgain = true
            t += dt
        }
        assertTrue(outAgain, "out through the same door")
        assertTrue(w.visiting == null && world.openDoor == null, "the door shut behind them on the way out")
        val x = w.x
        repeat(30 * 3) { world.step(dt, null, at) }
        assertTrue(abs(w.x - x) > 0.5f || w.pause > 0f, "walking back")
    }
}
