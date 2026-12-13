package dev.hivens.village

import dev.hivens.sound.api.SoundClip
import dev.hivens.sound.api.SoundLoop
import dev.hivens.sound.api.SoundOut
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.LocalDateTime
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The village heard: the wind follows the weather, snow that falls off a ledge is heard where it fell, and nothing piles up unheard. */
class SceneSoundsTest {

    private val width = 440
    private val height = 228
    private val clips = SceneClips()

    private fun world(at: LocalDateTime = LocalDateTime.of(2026, 12, 2, 22, 0)): World {
        val light = Light.at(at)
        return World(VillageArt(width, height, light).paint(), light)
    }

    private class Heard : SoundOut {
        val played = ArrayList<Played>()
        val loops = ArrayList<Loop>()

        class Played(val clip: SoundClip, val gain: Float, val pan: Float)

        class Loop(val clip: SoundClip, override var gain: Float, override var pan: Float) : SoundLoop {
            var closed = false
            override fun close() {
                closed = true
            }
        }

        override fun play(clip: SoundClip, gain: Float, pan: Float, pitch: Float) {
            played += Played(clip, gain, pan)
        }

        override fun loop(clip: SoundClip, gain: Float, pan: Float): SoundLoop = Loop(clip, gain, pan).also { loops += it }
    }

    private fun ears(out: SoundOut) = SceneSounds(out, lazyOf(clips))

    @Test
    fun `a winter night has one wind that follows the gusts, and it is let go when the sounds close`() {
        val out = Heard()
        val sounds = ears(out)
        val world = world()
        repeat(60) {
            world.step(1f / 30f, null, LocalDateTime.of(2026, 12, 2, 22, 0))
            sounds.hear(world, width, dark = true, dt = 1f / 30f)
        }
        assertEquals(1, out.loops.count { it.clip === clips.wind }, "one wind, not one a frame")
        val wind = out.loops.single { it.clip === clips.wind }
        assertTrue(wind.clip === clips.wind && wind.gain in 0.02f..0.15f, "a quiet wind at ${wind.gain}")
        sounds.close()
        assertTrue(wind.closed)
    }

    @Test
    fun `snow that falls off a ledge is heard on its side of the window, and what nobody hears is cleared`() {
        val out = Heard()
        val sounds = ears(out)
        val world = world()
        val snow = requireNotNull(world.snow)
        snow.heard += SnowSim.Heard(SnowSim.Kind.Shed, x = width * 0.9f, amount = 2f)
        sounds.hear(world, width, dark = true, dt = 1f / 30f)
        val fall = out.played.single()
        assertTrue(fall.clip in clips.crunch && fall.pan > 0.4f && fall.gain in 0.2f..0.6f, "heard at ${fall.pan} at ${fall.gain}")
        assertTrue(snow.heard.isEmpty())

        snow.heard += SnowSim.Heard(SnowSim.Kind.Shed, x = 10f, amount = 1f)
        world.forgetHeard()
        assertTrue(snow.heard.isEmpty())
    }

    @Test
    fun `a long sweep is heard a dozen times a second at most, not once a step`() {
        val out = Heard()
        val sounds = ears(out)
        val world = world()
        val snow = requireNotNull(world.snow)
        repeat(30) {
            repeat(2) { snow.heard += SnowSim.Heard(SnowSim.Kind.Swept, x = 200f, amount = 0.3f) }
            sounds.hear(world, width, dark = true, dt = 1f / 30f)
        }
        val swishes = out.played.count { it.clip in clips.swish }
        assertTrue(swishes in 8..13, "$swishes swishes in a second")
    }

    @Test
    fun `a burst is heard a little after it is seen`() {
        val out = Heard()
        val sounds = ears(out)
        val world = world(LocalDateTime.of(2027, 1, 1, 0, 1))
        world.step(1f / 30f, null, LocalDateTime.of(2027, 1, 1, 0, 1))
        val fireworks = requireNotNull(world.fireworks)
        fireworks.booms.clear()
        fireworks.booms += Fireworks.Boom(100f, 40f, crackles = true)
        sounds.hear(world, width, dark = true, dt = 1f / 30f)
        assertTrue(out.played.none { it.clip === clips.boom }, "not at once")
        repeat(40) { sounds.hear(world, width, dark = true, dt = 1f / 30f) }
        assertEquals(1, out.played.count { it.clip === clips.boom })
        assertEquals(1, out.played.count { it.clip === clips.crackle })
    }

    @Test
    fun `the sounds stay under full scale, the wind goes round without a step, and snow carries its fine crackle`() {
        val all = listOf(clips.wind, clips.tip, clips.boom, clips.crackle, clips.fire, clips.whoosh) + clips.crunch + clips.swish
        all.forEach { clip -> assertTrue((0 until clip.frames).all { abs(clip[it]) <= 1f }, "$clip clips") }
        listOf(clips.wind, clips.fire).forEach { loop ->
            val seam = abs(loop[loop.frames - 1] - loop[0])
            assertTrue(seam < 0.08f, "$loop steps by $seam where it goes round")
        }
        // The crackle is sharp: the sample to sample change is large against the level, as it is in no lowpassed thump.
        val crunch = clips.crunch.first()
        val roughness = (1 until crunch.frames).map { abs(crunch[it] - crunch[it - 1]) }.max()
        assertTrue(roughness > 0.1f, "the breaks in the snow are sharp: $roughness")
    }

    @Test
    fun `the campfire is heard faintly from afar and close up near the pointer, and a log on it whooshes`() {
        val out = Heard()
        val sounds = ears(out)
        val world = world()
        val fire = requireNotNull(world.fire)
        val night = LocalDateTime.of(2026, 12, 2, 22, 0)
        world.step(1f / 30f, null, night)
        sounds.hear(world, width, dark = true, dt = 1f / 30f)
        val loop = out.loops.single { it.clip === clips.fire }
        val far = loop.gain
        repeat(3) { world.step(1f / 30f, SnowSim.Pointer(fire.x.toFloat(), fire.ground - 4f, 0f, 0f), night) }
        sounds.hear(world, width, dark = true, dt = 1f / 30f)
        assertTrue(far in 0.02f..0.15f && loop.gain > far * 3f, "from afar $far, near ${loop.gain}")
        fire.feed()
        sounds.hear(world, width, dark = true, dt = 1f / 30f)
        assertEquals(1, out.played.count { it.clip === clips.whoosh })
        assertEquals(0, fire.fed)
    }

    /** Writes every sound of the village to WAV files beside the render frames, to be listened to. */
    @Test
    fun `the sounds are written out to listen to`() {
        val dir = File("build/render/sounds").apply { mkdirs() }
        writeWav(File(dir, "village-wind.wav"), clips.wind)
        clips.crunch.forEachIndexed { i, c -> writeWav(File(dir, "village-snow-fall-${i + 1}.wav"), c) }
        clips.swish.forEachIndexed { i, c -> writeWav(File(dir, "village-snow-swept-${i + 1}.wav"), c) }
        writeWav(File(dir, "village-snow-tip.wav"), clips.tip)
        writeWav(File(dir, "village-firework-boom.wav"), clips.boom)
        writeWav(File(dir, "village-firework-crackle.wav"), clips.crackle)
        writeWav(File(dir, "village-campfire.wav"), clips.fire)
        writeWav(File(dir, "village-campfire-log.wav"), clips.whoosh)
        assertTrue(File(dir, "village-wind.wav").length() > 44)
    }
}

/** [clip] as a 16-bit WAV file. */
internal fun writeWav(file: File, clip: SoundClip) {
    val samples = clip.frames * clip.channels
    val out = ByteBuffer.allocate(44 + samples * 2).order(ByteOrder.LITTLE_ENDIAN)
    out.put("RIFF".toByteArray()).putInt(36 + samples * 2).put("WAVE".toByteArray())
    out.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(clip.channels.toShort()).putInt(clip.rate)
    out.putInt(clip.rate * clip.channels * 2).putShort((clip.channels * 2).toShort()).putShort(16)
    out.put("data".toByteArray()).putInt(samples * 2)
    for (i in 0 until samples) out.putShort((clip[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort())
    file.writeBytes(out.array())
}
