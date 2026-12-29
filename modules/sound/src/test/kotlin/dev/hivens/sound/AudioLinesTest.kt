package dev.hivens.sound

import dev.hivens.audio.api.AudioLatency
import dev.hivens.audio.api.AudioOutput
import dev.hivens.audio.api.AudioRole
import dev.hivens.audio.api.AudioStream
import dev.hivens.libsound.AudioException
import dev.hivens.libsound.AudioFormat
import dev.hivens.libsound.AudioSink
import dev.hivens.libsound.Capabilities
import dev.hivens.libsound.ChannelLayout
import dev.hivens.libsound.PcmEncoding
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The mixer's line on the launcher's own output: what it asks the server for, and what it does with an answer of
 * no.
 *
 * None of it needs a device. The stream is asked what it accepts, so a sink that accepts what it was told to is the
 * whole apparatus: a ladder only ever exercised against a real server is tested on one machine's answers.
 */
class AudioLinesTest {

    @Test
    fun `it asks for the interface, at the shortest depth, under the name it was given`() {
        val output = FakeOutput()
        val line = audioLines(output, { "interface sounds" }).open(48_000)
        assertEquals(AudioStream(AudioRole.Interface, AudioLatency.Low, "interface sounds"), output.asked)
        assertEquals(48_000, requireNotNull(line).rate)
    }

    /** A press has to be heard with the press, so the depth is not the caller's to forget. */
    @Test
    fun `the depth is the shortest one whether a name is given or not`() {
        val output = FakeOutput()
        val _ = audioLines(output).open(44_100)
        assertEquals(AudioLatency.Low, requireNotNull(output.asked).latency)
        assertNull(output.asked?.name)
    }

    @Test
    fun `it takes float where the server takes float`() {
        val output = FakeOutput()
        val line = audioLines(output).open(48_000)
        val opened = requireNotNull(output.sink.opened)
        assertEquals(PcmEncoding.F32LE, opened.encoding)
        assertEquals(2, opened.channels)
        assertEquals(ChannelLayout.STEREO, opened.layout)
        assertEquals(48_000, opened.sampleRate)
        assertTrue(line != null)
    }

    /** The stream is asked what it accepts and opened once. An open that is refused is not how the mixer finds out. */
    @Test
    fun `it walks down to the floor when the server will not take float`() {
        val output = FakeOutput(refusing = setOf(PcmEncoding.F32LE, PcmEncoding.S32LE))
        val line = audioLines(output).open(48_000)
        assertEquals(PcmEncoding.S16LE, requireNotNull(output.sink.opened).encoding)
        assertEquals(listOf(PcmEncoding.S16LE), output.sink.tried, "opened once, in the shape it accepts")
        assertTrue(line != null)
    }

    /** The one rung above the floor, to show the order is a ladder and not a pair. */
    @Test
    fun `it takes the widest integer where float alone is refused`() {
        val output = FakeOutput(refusing = setOf(PcmEncoding.F32LE))
        val _ = audioLines(output).open(48_000)
        assertEquals(PcmEncoding.S32LE, requireNotNull(output.sink.opened).encoding)
    }

    /**
     * A machine the server will give nothing on. The mixer has one answer for that already, which is to drop
     * sounds rather than keep them, and it is reached by being told there is no line.
     */
    @Test
    fun `a stream that takes nothing at all is let go and answered as no line`() {
        val output = FakeOutput(refusing = PcmEncoding.entries.toSet())
        assertNull(audioLines(output).open(48_000))
        assertTrue(output.sink.closed, "a stream nobody can write to is not left open on the server")
    }

    /** A device can go between the question and the open, and that is no line either. */
    @Test
    fun `a stream that fails to open is let go and answered as no line`() {
        val output = FakeOutput(failing = true)
        assertNull(audioLines(output).open(48_000))
        assertTrue(output.sink.closed)
    }

    /** No provider in the build is an ordinary case, and the contract's own empty output is what answers it. */
    @Test
    fun `no provider means no line, and nothing thrown`() {
        assertNull(audioLines(AudioOutput.None).open(48_000))
    }

    @Test
    fun `stopping and starting the line is stopping and starting the stream`() {
        val output = FakeOutput()
        val line = requireNotNull(audioLines(output).open(48_000))
        line.pause()
        assertEquals(listOf("stop"), output.sink.calls)
        line.resume()
        assertEquals(listOf("stop", "start"), output.sink.calls)
        line.close()
        assertTrue(output.sink.closed)
    }

    /** The mixer closes a line that died and may be handed the same stream's successor, so a second close is fine. */
    @Test
    fun `closing a line twice is not an error`() {
        val output = FakeOutput(throwingOnClose = true)
        val line = requireNotNull(audioLines(output).open(48_000))
        line.close()
        line.close()
    }

    @Test
    fun `what the mixer wrote is what reached the stream`() {
        val output = FakeOutput()
        val line = requireNotNull(audioLines(output).open(48_000))
        line.write(floatArrayOf(1f, -1f, 0f, 0f), frames = 2)
        assertEquals(16, output.sink.written, "two frames of two channels, four bytes a sample")
    }

    @Test
    fun `float samples cross as their own bits`() {
        val out = ByteArray(4)
        pack(PcmEncoding.F32LE, floatArrayOf(1f), 1, out)
        assertContentEquals(byteArrayOf(0, 0, 0x80.toByte(), 0x3F), out)
    }

    @Test
    fun `an integer encoding takes the whole range`() {
        val out = ByteArray(4)
        pack(PcmEncoding.S16LE, floatArrayOf(1f, -1f), 2, out)
        assertContentEquals(byteArrayOf(0xFF.toByte(), 0x7F, 0x01, 0x80.toByte()), out)
    }

    /**
     * The mixer's limiter bends what is loud under a ceiling and does not promise the range. One sample past full
     * scale wraps to the opposite sign, which is heard as a click rather than as loudness, so it is clamped here.
     */
    @Test
    fun `a sample past full scale is clamped and not wrapped`() {
        val out = ByteArray(4)
        pack(PcmEncoding.S16LE, floatArrayOf(4f, -4f), 2, out)
        assertContentEquals(byteArrayOf(0xFF.toByte(), 0x7F, 0x01, 0x80.toByte()), out)
    }

    /** An output that hands out one stream, which refuses what it was told to refuse. */
    private class FakeOutput(
        refusing: Set<PcmEncoding> = emptySet(),
        throwingOnClose: Boolean = false,
        failing: Boolean = false,
    ) : AudioOutput {
        val sink = FakeSink(refusing, throwingOnClose, failing)
        var asked: AudioStream? = null
            private set

        override fun open(want: AudioStream): AudioSink {
            asked = want
            return sink
        }
    }

    private class FakeSink(
        refusing: Set<PcmEncoding>,
        private val throwingOnClose: Boolean,
        private val failing: Boolean,
    ) : AudioSink {
        override val capabilities: Capabilities = Capabilities.NONE
        override val acceptedEncodings: Set<PcmEncoding> = PcmEncoding.entries.toSet() - refusing
        override val format: AudioFormat? get() = opened
        override val isOpen: Boolean get() = opened != null && !closed
        val tried = mutableListOf<PcmEncoding>()
        val calls = mutableListOf<String>()
        var opened: AudioFormat? = null
            private set
        var written = 0
            private set
        var closed = false
            private set

        override fun open(format: AudioFormat) {
            tried += format.encoding
            if (failing || !accepts(format)) throw AudioException("not this stream")
            opened = format
        }

        override fun write(data: ByteArray, offset: Int, length: Int) {
            written += length
        }

        override fun stop() {
            calls += "stop"
        }

        override fun start() {
            calls += "start"
        }

        override fun flush() {
            calls += "flush"
        }

        override fun framePosition(): Long = 0

        override fun latencyNanos(): Long = 0

        override fun writableFrames(): Long = 0

        override fun underrunCount(): Long = 0

        override fun setVolume(volume: Float) = Unit

        override fun volume(): Float = 1f

        override fun close() {
            closed = true
            if (throwingOnClose) throw IllegalStateException("already gone")
        }
    }
}
