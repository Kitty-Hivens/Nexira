package dev.hivens.audio.libsound

import dev.hivens.audio.api.AudioRole
import dev.hivens.libsound.AudioFormat
import dev.hivens.libsound.AudioSink
import dev.hivens.libsound.Capabilities
import dev.hivens.libsound.ChannelLayout
import dev.hivens.libsound.ChannelPosition
import dev.hivens.libsound.MediaRole
import dev.hivens.libsound.PcmEncoding
import dev.hivens.skinema.audio.PcmFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNull
import kotlin.test.assertTrue
import dev.hivens.skinema.audio.PcmEncoding as SkinemaEncoding

/**
 * What crosses between the two libraries when a decoder opens a stream.
 *
 * Both sides describe a shape the same way on purpose, so the interesting cases are the ones where something
 * could be dropped on the way and nobody would hear a failure, only the wrong sound.
 */
class SkinemaAdapterTest {

    @Test
    fun `the whole shape crosses, not the channel count alone`() {
        val sink = FakeSink()
        SkinemaAdapter(sink).open(
            PcmFormat(
                sampleRate = 48_000,
                channels = 6,
                layout = "5.1(side)",
                encoding = SkinemaEncoding.S32LE,
                significantBits = 24,
            ),
        )
        val opened = requireNotNull(sink.opened)
        assertEquals(48_000, opened.sampleRate)
        assertEquals(6, opened.channels)
        assertEquals(PcmEncoding.S32LE, opened.encoding)
        assertEquals(24, opened.significantBits, "a 24 bit file in a 32 bit container is not 32 bits of signal")
        assertEquals(ChannelLayout.STANDARD.getValue("5.1(side)"), opened.layout)
    }

    /**
     * The fault this guards is silent rather than loud. Six channels is `5.1` or `5.1(side)`, they differ in
     * whether the last pair is the rear or the sides, and a sink handed the count alone picks the default for it.
     * The sound plays, nothing fails, and a film's rears come out of the sides.
     */
    @Test
    fun `the sides of a layout are not played as its rears`() {
        val sink = FakeSink()
        SkinemaAdapter(sink).open(
            PcmFormat(48_000, 6, "5.1(side)", SkinemaEncoding.S16LE, 16),
        )
        val layout = requireNotNull(sink.opened).layout
        assertEquals(listOf(ChannelPosition.SL, ChannelPosition.SR), layout.positions.takeLast(2))
        assertTrue(layout.isSpecified, "a layout the decoder named is a layout, not a count")
    }

    /** A stream that declared no layout crosses as the count it did declare, which is what FFmpeg means by it. */
    @Test
    fun `a stream that named no layout crosses as its count`() {
        val sink = FakeSink()
        SkinemaAdapter(sink).open(PcmFormat(44_100, 2, "2 channels", SkinemaEncoding.S16LE, 16))
        assertEquals(ChannelLayout.STEREO, requireNotNull(sink.opened).layout)
    }

    /**
     * A refusal is the protocol, so a layout nobody can place has to throw rather than be replaced: the caller
     * answers a refusal by asking again with a narrower shape, and stereo is the last rung it asks for.
     */
    @Test
    fun `a layout that cannot be placed is refused rather than guessed at`() {
        val sink = FakeSink()
        val _ = assertFails { SkinemaAdapter(sink).open(PcmFormat(48_000, 3, "quadrophonic", SkinemaEncoding.S16LE, 16)) }
        assertNull(sink.opened, "a refusal leaves nothing playing, because the next call is another open")
    }

    /** Every encoding one side names is one the other names, so nothing is converted to cross. */
    @Test
    fun `every encoding crosses as itself`() {
        for (encoding in SkinemaEncoding.entries) {
            val sink = FakeSink()
            SkinemaAdapter(sink).open(
                PcmFormat(48_000, 2, "stereo", encoding, encoding.bytesPerSample * 8),
            )
            assertEquals(encoding.name, requireNotNull(sink.opened).encoding.name)
        }
    }

    /**
     * The desktop acts on the role rather than displaying it, so every kind of sound the launcher makes has to
     * reach the server as itself. Exhaustive on purpose: a role added to the contract should stop the compiler
     * here rather than arrive as whatever the mapping falls through to.
     */
    @Test
    fun `every role the contract names maps onto one of libsound's`() {
        val output = LibsoundOutput()
        assertEquals(MediaRole.MUSIC, output.roleOf(AudioRole.Music))
        assertEquals(MediaRole.VIDEO, output.roleOf(AudioRole.Video))
        assertEquals(MediaRole.EVENT, output.roleOf(AudioRole.Interface))
        assertEquals(MediaRole.NOTIFICATION, output.roleOf(AudioRole.Notification))
        assertEquals(4, AudioRole.entries.size, "a new role needs a line above and one in roleOf")
    }

    /** Opens nothing and remembers what it was asked for, which is the whole question here. */
    private class FakeSink : AudioSink {
        var opened: AudioFormat? = null
            private set

        override val capabilities: Capabilities = Capabilities.NONE
        override val acceptedEncodings: Set<PcmEncoding> = PcmEncoding.entries.toSet()
        override val format: AudioFormat? get() = opened
        override val isOpen: Boolean get() = opened != null

        override fun open(format: AudioFormat) {
            opened = format
        }

        override fun write(data: ByteArray, offset: Int, length: Int) = Unit
        override fun start() = Unit
        override fun stop() = Unit
        override fun flush() = Unit
        override fun framePosition(): Long = 0
        override fun latencyNanos(): Long = 0
        override fun writableFrames(): Long = 0
        override fun underrunCount(): Long = 0
        override fun setVolume(volume: Float) = Unit
        override fun volume(): Float = 1f
        override fun close() = Unit
    }
}
