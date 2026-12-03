package dev.hivens.sound.api

import dev.hivens.widget.model.ApiVersion
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class SoundApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.soundApi")) { "the build did not pass nexira.soundApi" }
        assertEquals(SoundApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `a clip keeps its own copy of the samples it was made from`() {
        val samples = floatArrayOf(0.5f, -0.5f)
        val clip = SoundClip.mono(48_000, samples)
        samples[0] = 0f
        assertEquals(0.5f, clip[0])
        assertEquals(2, clip.frames)
    }

    @Test
    fun `a clip is mono or stereo and made of whole frames`() {
        assertFailsWith<IllegalArgumentException> { SoundClip(48_000, 3, FloatArray(3)) }
        assertFailsWith<IllegalArgumentException> { SoundClip(48_000, 2, FloatArray(3)) }
        assertFailsWith<IllegalArgumentException> { SoundClip(0, 1, FloatArray(1)) }
    }

    @Test
    fun `sixteen bit mono reads as the values written`() {
        val clip = SoundClip.wav(wav(format = 1, channels = 1, rate = 44_100, bits = 16) { putShort(16384).putShort(-32768).putShort(0) })
        assertEquals(44_100, clip.rate)
        assertEquals(1, clip.channels)
        assertEquals(3, clip.frames)
        assertEquals(0.5f, clip[0])
        assertEquals(-1f, clip[1])
        assertEquals(0f, clip[2])
    }

    @Test
    fun `eight and twenty four bit samples keep their sign`() {
        val eight = SoundClip.wav(wav(format = 1, channels = 1, rate = 8_000, bits = 8) { put(0.toByte()).put(128.toByte()).put(192.toByte()) })
        assertEquals(listOf(-1f, 0f, 0.5f), List(3) { eight[it] })
        val wide = SoundClip.wav(wav(format = 1, channels = 1, rate = 48_000, bits = 24) { put24(-4194304).put24(4194304) })
        assertEquals(listOf(-0.5f, 0.5f), List(2) { wide[it] })
    }

    @Test
    fun `float stereo behind an extensible header reads left then right`() {
        val clip = SoundClip.wav(wav(format = 0xFFFE, sub = 3, channels = 2, rate = 48_000, bits = 32) { putFloat(0.25f).putFloat(-0.75f) })
        assertEquals(2, clip.channels)
        assertEquals(1, clip.frames)
        assertEquals(0.25f, clip[0])
        assertEquals(-0.75f, clip[1])
    }

    @Test
    fun `what is not a mono or stereo WAV is refused`() {
        assertFailsWith<IllegalArgumentException> { SoundClip.wav("not a wave at all".encodeToByteArray()) }
        assertFailsWith<IllegalArgumentException> { SoundClip.wav(wav(format = 1, channels = 6, rate = 48_000, bits = 16) { putShort(0) }) }
        assertFailsWith<IllegalArgumentException> { SoundClip.wav(wav(format = 2, channels = 1, rate = 48_000, bits = 4) { putShort(0) }) }
    }

    @Test
    fun `the silent output takes everything and plays nothing`() {
        val clip = SoundClip.mono(48_000, FloatArray(4))
        SoundOut.Silent.play(clip)
        val loop = SoundOut.Silent.loop(clip, gain = 0.5f)
        assertSame(SoundLoop.Silent, loop)
        loop.gain = 1f
        loop.close()
        assertEquals(0f, loop.gain)
    }
}

/** A RIFF WAVE file of the given header, an odd chunk before fmt included, holding what [data] writes. */
private fun wav(format: Int, channels: Int, rate: Int, bits: Int, sub: Int = format, data: ByteBuffer.() -> Unit): ByteArray {
    val body = ByteBuffer.allocate(256).order(ByteOrder.LITTLE_ENDIAN).apply(data)
    val samples = body.array().copyOf(body.position())
    val fmtSize = if (format == 0xFFFE) 40 else 16
    val out = ByteBuffer.allocate(12 + 8 + 3 + 1 + 8 + fmtSize + 8 + samples.size).order(ByteOrder.LITTLE_ENDIAN)
    out.put("RIFF".encodeToByteArray()).putInt(out.capacity() - 8).put("WAVE".encodeToByteArray())
    // A chunk of an odd size, padded to an even one, which a reader steps over.
    out.put("junk".encodeToByteArray()).putInt(3).put(byteArrayOf(1, 2, 3)).put(0)
    out.put("fmt ".encodeToByteArray()).putInt(fmtSize)
    out.putShort(format.toShort()).putShort(channels.toShort()).putInt(rate)
    out.putInt(rate * channels * bits / 8).putShort((channels * bits / 8).toShort()).putShort(bits.toShort())
    if (format == 0xFFFE) out.putShort(22).putShort(bits.toShort()).putInt(3).putShort(sub.toShort()).put(ByteArray(14))
    out.put("data".encodeToByteArray()).putInt(samples.size).put(samples)
    return out.array()
}

private fun ByteBuffer.put24(value: Int): ByteBuffer = put(value.toByte()).put((value shr 8).toByte()).put((value shr 16).toByte())
