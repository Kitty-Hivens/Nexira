package dev.hivens.sound

import dev.hivens.sound.api.SoundClip
import dev.hivens.sound.api.SoundLoop
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class SoundMixerTest {

    private fun mixer(rate: Int = 48_000) = SoundMixer({ null }, rate, threaded = false).also { it.settle() }

    private fun SoundMixer.frames(count: Int): FloatArray = FloatArray(count * 2).also { render(it, count) }

    @Test
    fun `a mono clip in the middle plays as it was made on both sides, and then ends`() {
        val mixer = mixer()
        mixer.play(SoundClip.mono(48_000, floatArrayOf(0.1f, 0.2f, 0.3f, 0.4f)))
        val out = mixer.frames(6)
        assertEquals(listOf(0.1f, 0.1f, 0.2f, 0.2f, 0.3f, 0.3f, 0.4f, 0.4f, 0f, 0f, 0f, 0f), out.toList().map { round(it) })
        assertFalse(mixer.render(FloatArray(8), 4), "a clip that ended is heard no more")
    }

    @Test
    fun `pan takes the far side away and keeps the near one whole`() {
        val mixer = mixer()
        mixer.play(SoundClip.mono(48_000, floatArrayOf(0.5f)), pan = -1f)
        val out = mixer.frames(1)
        assertEquals(0.5f, round(out[0]))
        assertEquals(0f, round(out[1]))
    }

    @Test
    fun `a clip at half the rate plays twice as long, and a pitch of two plays it in half the time`() {
        val slow = mixer()
        slow.play(SoundClip.mono(24_000, FloatArray(100) { 0.5f }))
        val heard = slow.frames(400).toList().chunked(2).count { it[0] != 0f }
        assertTrue(heard in 199..200, "heard for $heard frames")

        val quick = mixer()
        quick.play(SoundClip.mono(48_000, FloatArray(100) { 0.5f }), pitch = 2f)
        assertEquals(50, quick.frames(200).toList().chunked(2).count { it[0] != 0f })
    }

    @Test
    fun `a loop fades in, goes round, glides to a new gain, and fades out when closed`() {
        val mixer = mixer()
        val loop = mixer.loop(SoundClip.mono(48_000, FloatArray(480) { 0.5f }), gain = 1f)
        val start = mixer.frames(9_600)
        assertTrue(abs(start[0]) < 0.01f, "it starts from nothing")
        assertTrue(abs(start[2 * 9_599] - 0.5f) < 0.005f, "and is whole a fifth of a second later, past its own end, at ${start[2 * 9_599]}")
        loop.gain = 0.5f
        val after = mixer.frames(9_600)
        assertTrue(abs(after[2 * 9_599] - 0.25f) < 0.005f, "glided to half, at ${after[2 * 9_599]}")
        loop.close()
        mixer.frames(19_200)
        assertFalse(mixer.render(FloatArray(512), 256), "closed and faded, it is gone")
    }

    @Test
    fun `however many sounds play at once the stream stays under one`() {
        val mixer = mixer()
        repeat(20) { mixer.play(SoundClip.mono(48_000, FloatArray(64) { 0.9f })) }
        val out = mixer.frames(64)
        assertTrue(out.all { abs(it) < 1f }, "loudest was ${out.maxOf(::abs)}")
        assertTrue(out[0] > 0.95f, "and it is still loud")
    }

    @Test
    fun `quietened outright, a one-shot is dropped and the stream glides down, and the volume scales what is let through`() {
        val mixer = mixer()
        mixer.volume = 0.5f
        mixer.settle()
        mixer.play(SoundClip.mono(48_000, floatArrayOf(0.4f)))
        assertEquals(0.2f, round(mixer.frames(1)[0]))

        mixer.quieten("away", 0f)
        mixer.play(SoundClip.mono(48_000, floatArrayOf(0.4f)))
        assertFalse(mixer.render(FloatArray(2), 1), "nothing was taken while silent")

        mixer.release("away")
        val loop = mixer.loop(SoundClip.mono(48_000, FloatArray(10) { 0.4f }))
        mixer.quieten("music", 0.25f)
        val out = mixer.frames(9_600)
        assertEquals(0.05f, round(out[2 * 9_599]), "a half volume, a quarter for the music, of a loop at 0.4")
        loop.close()
    }

    @Test
    fun `a mixer whose line will not open drops what it is given and hands out silent loops`() {
        val opened = CountDownLatch(1)
        val mixer = SoundMixer({ opened.countDown(); null })
        mixer.play(SoundClip.mono(48_000, floatArrayOf(0.5f)))
        assertTrue(opened.await(5, TimeUnit.SECONDS))
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        var loop = mixer.loop(SoundClip.mono(48_000, floatArrayOf(0.5f)))
        while (loop !== SoundLoop.Silent && System.nanoTime() < deadline) {
            Thread.sleep(10)
            loop = mixer.loop(SoundClip.mono(48_000, floatArrayOf(0.5f)))
        }
        assertSame(SoundLoop.Silent, loop)
        mixer.close()
    }

    @Test
    fun `a line that opens is written in pacing blocks and stopped once nothing is heard for a second`() {
        val line = RecordingLine()
        val mixer = SoundMixer({ line })
        mixer.play(SoundClip.mono(48_000, FloatArray(480) { 0.5f }))
        assertTrue(line.paused.await(5, TimeUnit.SECONDS), "the line was stopped")
        assertTrue(line.written >= 48_000, "about a second was written before it stopped, ${line.written} frames")
        assertTrue(line.loud >= 470, "the clip itself was in it, ${line.loud} frames")
        mixer.close()
        assertTrue(line.closed)
    }

    /** The sound server starting anew took the interface's sounds away until the launcher was started again. */
    @Test
    fun `a line that dies is opened again for a loop that plays, and asked for until there is one`() {
        val second = RecordingLine()
        val asked = AtomicInteger()
        val mixer = SoundMixer({
            when (asked.incrementAndGet()) {
                1 -> object : PcmLine by RecordingLine() {
                    override fun write(samples: FloatArray, frames: Int) = throw IOException("the server went")
                }
                2 -> null
                else -> second
            }
        }, 48_000, threaded = true, askAgain = TimeUnit.MILLISECONDS.toNanos(20))
        val loop = mixer.loop(SoundClip.mono(48_000, FloatArray(480) { 0.5f }))
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (second.loud == 0 && System.nanoTime() < deadline) Thread.sleep(5)
        assertTrue(second.loud > 0, "the loop goes on in the line there is now")
        assertEquals(3, asked.get())
        loop.close()
        mixer.close()
    }

    @Test
    fun `a sound after a refused line asks for one again, and not at once`() {
        val line = RecordingLine()
        val asked = AtomicInteger()
        val mixer = SoundMixer({ if (asked.incrementAndGet() == 1) null else line }, 48_000, threaded = true, askAgain = TimeUnit.MILLISECONDS.toNanos(300))
        val clip = SoundClip.mono(48_000, FloatArray(480) { 0.5f })
        val began = System.nanoTime()
        while (line.loud == 0 && System.nanoTime() - began < TimeUnit.SECONDS.toNanos(5)) {
            mixer.play(clip)
            Thread.sleep(10)
        }
        assertTrue(line.loud > 0)
        assertEquals(2, asked.get())
        assertTrue(System.nanoTime() - began >= TimeUnit.MILLISECONDS.toNanos(300))
        mixer.close()
    }

    private class RecordingLine : PcmLine {
        override val rate = 48_000
        val paused = CountDownLatch(1)

        @Volatile
        var written = 0

        @Volatile
        var loud = 0

        @Volatile
        var closed = false

        override fun write(samples: FloatArray, frames: Int) {
            written += frames
            for (i in 0 until frames) if (samples[2 * i] != 0f) loud++
        }

        override fun pause() = paused.countDown()
        override fun resume() = Unit
        override fun close() {
            closed = true
        }
    }
}

private fun round(x: Float): Float = Math.round(x * 1000f) / 1000f
