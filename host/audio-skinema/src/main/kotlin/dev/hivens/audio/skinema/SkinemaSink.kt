package dev.hivens.audio.skinema

import dev.hivens.libsound.AudioException
import dev.hivens.libsound.AudioFormat
import dev.hivens.libsound.AudioSink
import dev.hivens.libsound.ChannelLayout
import dev.hivens.libsound.PcmEncoding
import dev.hivens.skinema.audio.PcmFormat
import dev.hivens.skinema.audio.PcmSink
import dev.hivens.skinema.audio.PcmEncoding as SkinemaEncoding

/** This stream as the sink of a skinema player, which closes it. */
fun AudioSink.forSkinema(): PcmSink = SkinemaSink(this)

/**
 * The two contracts line up method for method, so this holds no state. A format the stream does not take is refused,
 * which is how the player learns to ask for a narrower one.
 */
private class SkinemaSink(private val sink: AudioSink) : PcmSink {

    override fun open(format: PcmFormat) = sink.open(
        AudioFormat(
            sampleRate = format.sampleRate,
            channels = format.channels,
            encoding = encodingOf(format.encoding),
            layout = layoutOf(format.layout),
            significantBits = format.significantBits,
        ),
    )

    /**
     * Both sides use FFmpeg's names. A name nobody can place is refused, never replaced by the channel count: six
     * channels are `5.1` or `5.1(side)`, and a guess plays the rears of a film through its sides.
     */
    private fun layoutOf(name: String): ChannelLayout =
        ChannelLayout.of(name) ?: throw AudioException("no channel layout is named $name")

    /** Exhaustive, so an encoding added on either side stops the build. */
    private fun encodingOf(encoding: SkinemaEncoding): PcmEncoding = when (encoding) {
        SkinemaEncoding.U8 -> PcmEncoding.U8
        SkinemaEncoding.S16LE -> PcmEncoding.S16LE
        SkinemaEncoding.S32LE -> PcmEncoding.S32LE
        SkinemaEncoding.F32LE -> PcmEncoding.F32LE
        SkinemaEncoding.F64LE -> PcmEncoding.F64LE
    }

    override fun write(data: ByteArray, offset: Int, length: Int) = sink.write(data, offset, length)

    override fun stop() = sink.stop()

    override fun start() = sink.start()

    override fun flush() = sink.flush()

    override fun framePosition(): Long = sink.framePosition()

    override fun setVolume(volume: Float) = sink.setVolume(volume)

    override fun close() = sink.close()
}
