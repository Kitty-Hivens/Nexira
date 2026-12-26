package dev.hivens.audio.android

import android.media.AudioAttributes
import android.media.AudioTrack
import dev.hivens.libsound.AudioException
import dev.hivens.libsound.AudioFormat
import dev.hivens.libsound.AudioSink
import dev.hivens.libsound.Capabilities
import dev.hivens.libsound.Capability
import dev.hivens.libsound.PcmEncoding
import java.nio.ByteBuffer
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import android.media.AudioFormat as TrackFormat

/** A stream of the phone's mixer as libsound's sink. [low] asks for the short path, which the phone may refuse silently. */
internal class AudioTrackSink(private val usage: Int, private val low: Boolean) : AudioSink {

    /** [before] is what was played before the last flush, which the track counts from zero again. */
    private class Line(val format: AudioFormat, val track: AudioTrack) {
        var before = 0L
        var written = 0L

        fun played(): Long = before + (track.playbackHeadPosition.toLong() and 0xFFFF_FFFFL)
        fun queued(): Long = (written - played()).coerceAtLeast(0)
    }

    // Held for every call but the write itself, which waits for the device and must not keep a stop or a close waiting.
    private val lock = ReentrantLock()
    private val moved = lock.newCondition()
    private var line: Line? = null
    private var stopped = false
    private var level = 1f

    override val capabilities: Capabilities = Capabilities.of(Capability.DEVICE_POSITION, Capability.UNDERRUN_COUNT)
    override val acceptedEncodings: Set<PcmEncoding> = setOf(PcmEncoding.F32LE, PcmEncoding.S16LE)
    override val format: AudioFormat? get() = lock.withLock { line?.format }
    override val isOpen: Boolean get() = lock.withLock { line != null }

    override fun accepts(format: AudioFormat): Boolean =
        format.encoding in acceptedEncodings && format.channels in 1..2 && format.sampleRate in RATES

    override fun open(format: AudioFormat) {
        if (!accepts(format)) throw AudioException("a phone's stream does not take $format")
        lock.withLock {
            letGo()
            val track = try {
                trackOf(format)
            } catch (e: RuntimeException) {
                throw AudioException("the phone gave no stream for $format", e)
            }
            line = Line(format, track)
            stopped = false
            val _ = track.setVolume(level)
            try {
                track.play()
            } catch (e: IllegalStateException) {
                letGo()
                throw AudioException("the phone's stream did not start", e)
            }
        }
    }

    override fun write(data: ByteArray, offset: Int, length: Int) {
        val left = ByteBuffer.wrap(data, offset, length)
        while (left.hasRemaining()) {
            val on = lock.withLock {
                while (line != null && stopped) moved.awaitUninterruptibly()
                line
            } ?: throw AudioException("the stream is closed")
            // Short of the whole where the stream is stopped under it.
            val took = on.track.write(left, left.remaining(), AudioTrack.WRITE_BLOCKING)
            if (took < 0) throw AudioException("the phone's stream failed with $took")
            lock.withLock { on.written += took / on.format.bytesPerFrame }
        }
    }

    override fun start() {
        lock.withLock {
            stopped = false
            line?.track?.play()
            moved.signalAll()
        }
    }

    override fun stop() {
        lock.withLock {
            stopped = true
            line?.track?.pause()
        }
    }

    override fun flush() {
        lock.withLock {
            val on = line ?: return
            // A running track ignores a flush.
            on.track.pause()
            on.before = on.played()
            on.written = on.before
            on.track.flush()
            if (!stopped) on.track.play()
        }
    }

    override fun framePosition(): Long = lock.withLock { line?.played() ?: 0L }

    override fun latencyNanos(): Long =
        lock.withLock { line?.let { it.queued() * TimeUnit.SECONDS.toNanos(1) / it.format.sampleRate } ?: 0L }

    override fun writableFrames(): Long =
        lock.withLock { line?.let { (it.track.bufferSizeInFrames - it.queued()).coerceAtLeast(0) } ?: 0L }

    override fun underrunCount(): Long = lock.withLock { line?.track?.underrunCount?.toLong() ?: 0L }

    override fun setVolume(volume: Float) {
        lock.withLock {
            level = volume.coerceIn(0f, 1f)
            val _ = line?.track?.setVolume(level)
        }
    }

    override fun volume(): Float = lock.withLock { level }

    override fun close() {
        lock.withLock {
            letGo()
            moved.signalAll()
        }
    }

    /** Lets the track go, pausing it first, which ends a write in flight. */
    private fun letGo() {
        val track = line?.track ?: return
        line = null
        val _ = runCatching { track.pause() }
        track.release()
    }

    private fun trackOf(format: AudioFormat): AudioTrack = AudioTrack.Builder()
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(usage).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
        )
        .setAudioFormat(
            TrackFormat.Builder()
                .setSampleRate(format.sampleRate)
                .setChannelMask(if (format.channels == 1) TrackFormat.CHANNEL_OUT_MONO else TrackFormat.CHANNEL_OUT_STEREO)
                .setEncoding(if (format.encoding == PcmEncoding.F32LE) TrackFormat.ENCODING_PCM_FLOAT else TrackFormat.ENCODING_PCM_16BIT)
                .build(),
        )
        .setPerformanceMode(if (low) AudioTrack.PERFORMANCE_MODE_LOW_LATENCY else AudioTrack.PERFORMANCE_MODE_NONE)
        .build()

    private companion object {
        /** What `AudioTrack` takes on every phone. */
        val RATES = 4_000..192_000
    }
}
