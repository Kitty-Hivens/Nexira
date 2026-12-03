package dev.hivens.sound

import dev.hivens.libsound.AudioBackend
import dev.hivens.libsound.AudioFormat
import dev.hivens.libsound.AudioSink
import dev.hivens.libsound.LatencyProfile
import dev.hivens.libsound.MediaRole
import dev.hivens.libsound.PcmEncoding
import dev.hivens.libsound.SinkConfig
import dev.hivens.libsound.audio.AudioBackends

/**
 * The sound server through libsound: PipeWire spoken natively, PulseAudio, CoreAudio, WASAPI or JavaSound, whichever
 * the machine has. The stream is the launcher's own row in the system mixer, marked as event sounds, with a short
 * buffer so a press is heard with the press.
 */
actual fun systemLines(): PcmLineOpener = PcmLineOpener { rate ->
    val backend = AudioBackends.open(APPLICATION) ?: return@PcmLineOpener null
    try {
        val sink = backend.createSink(
            SinkConfig(
                applicationName = APPLICATION,
                applicationId = APPLICATION_ID,
                iconName = ICON,
                mediaRole = MediaRole.EVENT,
                latency = LatencyProfile.LOW,
            ),
        )
        val encoding = if (PcmEncoding.F32LE in sink.acceptedEncodings) PcmEncoding.F32LE else PcmEncoding.S16LE
        sink.open(AudioFormat(rate, 2, encoding))
        LibsoundLine(backend, sink, rate, encoding)
    } catch (e: Exception) {
        backend.close()
        throw e
    }
}

private class LibsoundLine(
    private val backend: AudioBackend,
    private val sink: AudioSink,
    override val rate: Int,
    private val encoding: PcmEncoding,
) : PcmLine {
    private var bytes = ByteArray(0)

    override fun write(samples: FloatArray, frames: Int) {
        val count = frames * 2
        val width = encoding.bytesPerSample
        if (bytes.size < count * width) bytes = ByteArray(count * width)
        for (i in 0 until count) {
            val at = i * width
            if (encoding == PcmEncoding.F32LE) {
                val bits = samples[i].toRawBits()
                bytes[at] = bits.toByte()
                bytes[at + 1] = (bits shr 8).toByte()
                bytes[at + 2] = (bits shr 16).toByte()
                bytes[at + 3] = (bits shr 24).toByte()
            } else {
                val value = (samples[i].coerceIn(-1f, 1f) * 32767f).toInt()
                bytes[at] = value.toByte()
                bytes[at + 1] = (value shr 8).toByte()
            }
        }
        sink.write(bytes, 0, count * width)
    }

    override fun pause() = sink.stop()

    override fun resume() = sink.start()

    override fun close() {
        sink.close()
        backend.close()
    }
}

private const val APPLICATION = "Nexira"
private const val APPLICATION_ID = "dev.hivens.nexira"
private const val ICON = "nexira"
