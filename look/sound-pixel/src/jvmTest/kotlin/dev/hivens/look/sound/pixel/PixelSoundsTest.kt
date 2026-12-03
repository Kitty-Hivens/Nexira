package dev.hivens.look.sound.pixel

import dev.hivens.look.sound.api.Sound
import dev.hivens.look.sound.api.SoundApi
import dev.hivens.look.sound.api.SoundRole
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class PixelSoundsTest {

    @Test
    fun `the module brings the pixel family of the sound axis, named in every language it ships`() {
        assertEquals(Sound.id, PixelSoundProvider.axis)
        assertEquals("pixel", PixelSoundProvider.family)
        assertEquals(SoundApi.VERSION, PixelSoundProvider.contract)
        assertEquals(listOf<Any>(PixelSoundProvider), SoundPixelModule.contributions)
        assertTrue(SoundPixelModule.strings.tables.values.all { PixelSoundProvider.label in it && SoundPixelModule.name in it })
    }

    @Test
    fun `every role has a short sound that is heard, never clips, and starts and ends quiet`() {
        SoundRole.entries.forEach { role ->
            val cue = assertNotNull(PixelSounds.answers.cue(role), "$role")
            val clip = cue.clip
            val samples = List(clip.frames * clip.channels) { clip[it] }
            val peak = samples.maxOf(::abs)
            assertTrue(clip.seconds in 0.01..0.4, "$role lasts ${clip.seconds} s")
            assertTrue(peak in 0.3f..1f, "$role peaks at $peak")
            assertTrue(abs(samples.last()) < 0.01f, "$role ends on ${samples.last()}")
            assertTrue(abs(samples.first()) < 0.2f, "$role starts on ${samples.first()}")
        }
    }

    @Test
    fun `one ask of a role answers the same cue every time`() {
        SoundRole.entries.forEach { assertSame(PixelSounds.answers.cue(it), PixelSounds.answers.cue(it)) }
    }

    /** Writes every role's sound to a WAV file, to be listened to. */
    @Test
    fun `the sounds are written out to listen to`() {
        val dir = File("build/render/sounds").apply { mkdirs() }
        SoundRole.entries.forEach { role ->
            val clip = PixelSounds.answers.cue(role)!!.clip
            val out = ByteBuffer.allocate(44 + clip.frames * 2).order(ByteOrder.LITTLE_ENDIAN)
            out.put("RIFF".toByteArray()).putInt(36 + clip.frames * 2).put("WAVE".toByteArray())
            out.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(clip.rate).putInt(clip.rate * 2).putShort(2).putShort(16)
            out.put("data".toByteArray()).putInt(clip.frames * 2)
            for (i in 0 until clip.frames) out.putShort((clip[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort())
            File(dir, "pixel-${role.name.lowercase()}.wav").writeBytes(out.array())
        }
        assertTrue(File(dir, "pixel-press.wav").length() > 44)
    }
}
