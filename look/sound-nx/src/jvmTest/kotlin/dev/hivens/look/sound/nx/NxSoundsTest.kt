package dev.hivens.look.sound.nx

import dev.hivens.look.sound.api.Sound
import dev.hivens.look.sound.api.SoundApi
import dev.hivens.look.sound.api.SoundRole
import dev.hivens.sound.api.SoundClip
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class NxSoundsTest {
    private val silent = setOf(SoundRole.Hover, SoundRole.Letter, SoundRole.Step)

    @Test
    fun `the module brings the nx family of the sound axis, named in every language it ships`() {
        assertEquals(Sound.id, NxSoundProvider.axis)
        assertEquals("nx", NxSoundProvider.family)
        assertEquals(SoundApi.VERSION, NxSoundProvider.contract)
        assertEquals(listOf<Any>(NxSoundProvider), SoundNxModule.contributions)
        assertTrue(SoundNxModule.strings.tables.values.all { NxSoundProvider.label in it && SoundNxModule.name in it })
    }

    @Test
    fun `what happens too often is silent, and every other role is heard, never clips and ends on nothing`() {
        silent.forEach { assertNull(NxSounds.answers.cue(it), "$it") }
        (SoundRole.entries - silent).forEach { role ->
            val cue = assertNotNull(NxSounds.answers.cue(role), "$role")
            val samples = List(cue.clip.frames) { cue.clip[it] }
            assertTrue(samples.maxOf(::abs) in 0.5f..0.9f, "$role")
            assertTrue(abs(samples.first()) < 0.05f && abs(samples.last()) < 0.01f, "$role begins and ends on nothing")
            assertTrue(cue.clip.seconds < 0.8, "$role")
            assertSame(cue, NxSounds.answers.cue(role))
        }
    }

    /** Writes every sound as loud as it is played, and a stretch of use, to be listened to. */
    @Test
    fun `the sounds are written out to listen to`() {
        val dir = File("build/render/sounds").apply { mkdirs() }
        fun cue(role: SoundRole) = assertNotNull(NxSounds.answers.cue(role))
        (SoundRole.entries - silent).forEach { role ->
            write(File(dir, "nx-${role.name.lowercase()}.wav"), mix(listOf(0.1 to role), 1.0))
        }
        val use = listOf(
            0.3 to SoundRole.Press, 0.9 to SoundRole.Press, 1.2 to SoundRole.Press,
            1.9 to SoundRole.Press, 1.93 to SoundRole.Open, 3.0 to SoundRole.Turn, 3.5 to SoundRole.Turn,
            5.6 to SoundRole.Close, 6.6 to SoundRole.Refused, 7.6 to SoundRole.Notice,
        )
        write(File(dir, "nx-use.wav"), mix(use, 9.0))
        assertTrue(File(dir, "nx-use.wav").length() > 44)
        assertTrue(cue(SoundRole.Press).gain < 0.5f)
    }

    private fun mix(played: List<Pair<Double, SoundRole>>, seconds: Double): FloatArray {
        val random = Random(1)
        val out = FloatArray((seconds * Mallet.RATE).toInt())
        for ((at, role) in played) {
            val cue = assertNotNull(NxSounds.answers.cue(role))
            val pitch = 1f + (random.nextFloat() * 2f - 1f) * cue.pitchSpread
            val from = (at * Mallet.RATE).toInt()
            for (i in 0 until (cue.clip.frames / pitch).toInt()) if (from + i < out.size) out[from + i] += sample(cue.clip, i * pitch) * cue.gain
        }
        return out
    }

    private fun sample(clip: SoundClip, at: Float): Float {
        val i = at.toInt().coerceAtMost(clip.frames - 1)
        val next = (i + 1).coerceAtMost(clip.frames - 1)
        return clip[i] + (clip[next] - clip[i]) * (at - i)
    }

    private fun write(file: File, samples: FloatArray) {
        val out = ByteBuffer.allocate(44 + samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        out.put("RIFF".toByteArray()).putInt(36 + samples.size * 2).put("WAVE".toByteArray())
        out.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(Mallet.RATE).putInt(Mallet.RATE * 2).putShort(2).putShort(16)
        out.put("data".toByteArray()).putInt(samples.size * 2)
        for (s in samples) out.putShort((s.coerceIn(-1f, 1f) * 32767f).toInt().toShort())
        file.writeBytes(out.array())
    }
}
