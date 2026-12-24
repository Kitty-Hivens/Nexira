package dev.hivens.sound

import dev.hivens.audio.api.AudioLatency
import dev.hivens.audio.api.AudioOutput
import dev.hivens.audio.api.AudioRole
import dev.hivens.audio.api.AudioStream
import dev.hivens.libsound.AudioFormat
import dev.hivens.libsound.AudioSink
import dev.hivens.libsound.PcmEncoding
import org.slf4j.LoggerFactory

/**
 * The mixer's line, on the stream the launcher's own output hands out.
 *
 * The mixer used to open a connection to the sound server itself, which made a launcher that plays a video and
 * makes a sound hold two of them and show two rows in a volume panel. It asks the contract now, so there is one
 * connection for the process however many things are playing, and a stream of it per thing: the mixer's is the
 * interface's, at the shortest depth the server will grant, because a press has to be heard with the press.
 *
 * Nothing here is specific to a platform any more, which is why this replaced an expect and two actuals. Android
 * was silent not because Android cannot play but because this module knew only one backend and that backend had no
 * Android. The day a provider answers the contract there, the mixer plays there, and this file does not change.
 *
 * [output] is the contract's own find unless a caller hands another, which only a test does. [named] is asked as the
 * line opens, for what the desktop's mixer shows it as.
 */
fun audioLines(output: AudioOutput = AudioOutput.found, named: () -> String? = { null }): PcmLineOpener = PcmLineOpener { rate ->
    val sink = output.open(AudioStream(AudioRole.Interface, AudioLatency.Low, named()))
    sink?.let { negotiate(it, rate) }
}

private val log = LoggerFactory.getLogger("dev.hivens.sound.AudioLines")

/**
 * Opens [sink] in the widest shape of [LADDER] it accepts. Where it accepts none, or the device fails, the stream is let
 * go and the mixer is told there is no line, and it drops its sounds.
 */
private fun negotiate(sink: AudioSink, rate: Int): PcmLine? {
    val format = LADDER.map { AudioFormat(rate, CHANNELS, it) }.firstOrNull(sink::accepts)
    try {
        if (format != null) {
            sink.open(format)
            return SinkLine(sink, rate, format.encoding)
        }
        log.debug("The sound stream accepts none of {}", LADDER)
    } catch (e: Exception) {
        log.debug("The sound stream could not be opened", e)
    } catch (e: LinkageError) {
        // A binding whose system library does not load fails as an Error.
        log.debug("The sound stream could not be opened", e)
    }
    val _ = runCatching { sink.close() }
    return null
}

/** Float first, since the mixer mixes in float, then the widest integer, then the encoding every sink accepts. */
private val LADDER = listOf(PcmEncoding.F32LE, PcmEncoding.S32LE, PcmEncoding.S16LE)

/** One line of the mixer's, writing the shape that was agreed. */
private class SinkLine(
    private val sink: AudioSink,
    override val rate: Int,
    private val encoding: PcmEncoding,
) : PcmLine {

    /** Grown to what a block needs and then reused, since the mixer writes one block after another forever. */
    private var bytes = ByteArray(0)

    override fun write(samples: FloatArray, frames: Int) {
        val count = frames * CHANNELS
        val length = count * encoding.bytesPerSample
        if (bytes.size < length) bytes = ByteArray(length)
        pack(encoding, samples, count, bytes)
        sink.write(bytes, 0, length)
    }

    override fun pause() = sink.stop()

    override fun resume() = sink.start()

    // The mixer closes a line that died, and the line it is handed next may be this one's successor on the same
    // stream, so this may not throw whatever the sink makes of being closed twice.
    override fun close() {
        val _ = runCatching { sink.close() }
    }
}

/**
 * Writes [count] samples of [samples] into [out] in [encoding], interleaved and little-endian.
 *
 * The choice is made once, outside the loop, rather than per sample. Integer encodings are clamped first because
 * the mixer's limiter bends what is loud under its ceiling and does not promise the range: one sample past full
 * scale wraps to the opposite sign, which is heard as a click rather than as loudness.
 */
internal fun pack(encoding: PcmEncoding, samples: FloatArray, count: Int, out: ByteArray) {
    when (encoding) {
        PcmEncoding.F32LE -> for (i in 0 until count) {
            val bits = samples[i].toRawBits()
            val at = i * 4
            out[at] = bits.toByte()
            out[at + 1] = (bits shr 8).toByte()
            out[at + 2] = (bits shr 16).toByte()
            out[at + 3] = (bits shr 24).toByte()
        }

        PcmEncoding.S32LE -> for (i in 0 until count) {
            val value = (samples[i].coerceIn(-1f, 1f) * S32_FULL).toInt()
            val at = i * 4
            out[at] = value.toByte()
            out[at + 1] = (value shr 8).toByte()
            out[at + 2] = (value shr 16).toByte()
            out[at + 3] = (value shr 24).toByte()
        }

        PcmEncoding.S16LE -> for (i in 0 until count) {
            val value = (samples[i].coerceIn(-1f, 1f) * S16_FULL).toInt()
            val at = i * 2
            out[at] = value.toByte()
            out[at + 1] = (value shr 8).toByte()
        }

        PcmEncoding.U8, PcmEncoding.F64LE ->
            error("the mixer asks for nothing but $LADDER, and $encoding is not among them")
    }
}

/** Two, because the mixer pans every voice between a left and a right and has nowhere else to put a channel. */
private const val CHANNELS = 2

/** Full scale for the signed integer encodings, which is one short of the container on the positive side. */
private const val S32_FULL = 2_147_483_647f
private const val S16_FULL = 32_767f
