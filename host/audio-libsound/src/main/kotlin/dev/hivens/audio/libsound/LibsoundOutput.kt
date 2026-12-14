package dev.hivens.audio.libsound

import dev.hivens.app.information.api.AppInformation
import dev.hivens.audio.api.AudioLatency
import dev.hivens.audio.api.AudioOutput
import dev.hivens.audio.api.AudioRole
import dev.hivens.audio.api.AudioStream
import dev.hivens.libsound.AudioBackend
import dev.hivens.libsound.AudioException
import dev.hivens.libsound.AudioFormat
import dev.hivens.libsound.AudioSink
import dev.hivens.libsound.Capability
import dev.hivens.libsound.ChannelLayout
import dev.hivens.libsound.LatencyProfile
import dev.hivens.libsound.MediaRole
import dev.hivens.libsound.PcmEncoding
import dev.hivens.libsound.SinkConfig
import dev.hivens.libsound.audio.AudioBackends
import dev.hivens.skinema.audio.PcmFormat
import dev.hivens.skinema.audio.PcmSink
import dev.hivens.skinema.audio.PcmEncoding as SkinemaEncoding
import org.slf4j.LoggerFactory

/**
 * Where the launcher's decoded sound leaves, when the system will have it by name.
 *
 * Without a provider a decoder opens a line for itself, and what the desktop's mixer shows is an
 * anonymous row labelled with the virtual machine's process name: no icon, no media role, a volume
 * slider belonging to the whole JVM rather than to the track, and a buffer deep enough that a level
 * change is heard a fifth of a second after it is made. Through libsound it is a stream called
 * Nexira that a person can find, turn down, move to another device or point an EasyEffects rule at,
 * and on Linux it speaks PipeWire natively rather than through its PulseAudio server.
 *
 * One backend for the process and a sink per track, which is the shape both libraries expect: a
 * backend is a connection to the sound server, a sink is one stream on it. The caller hands each
 * sink to its decoder and the decoder closes it, so nothing here tracks them.
 *
 * Null is an ordinary answer at every step. A machine with no device at all, a backend that will
 * not load its system library, a sink the server refuses: each of those simply means the decoder
 * opens its own line as it always did. Sound is the feature, identity in the mixer is the
 * improvement, and losing the second must never cost the first.
 */
public class LibsoundOutput : AudioOutput, AutoCloseable {

    private val log = LoggerFactory.getLogger(LibsoundOutput::class.java)

    /**
     * Who the streams say they belong to: the name, the identifier and the icon a volume panel shows
     * the row under. Asked of the contract when the first stream opens, not at construction, since
     * nothing here needs to know before something plays.
     */
    private val identity: AppInformation get() = AppInformation.found

    private var backend: AudioBackend? = null
    private var attempted = false
    private val lock = Any()

    /**
     * A sink for one track, or null to let the decoder open its own line.
     *
     * The backend is opened on the first call rather than at construction: it is a connection to
     * the sound server, and a launcher that never plays anything has no business holding one.
     */
    override fun open(want: AudioStream): PcmSink? {
        val open = backendOrNull() ?: return null
        return try {
            SkinemaAdapter(
                open.createSink(
                    SinkConfig(
                        applicationName = identity.name,
                        applicationId = identity.id,
                        iconName = identity.icon,
                        mediaName = want.name,
                        mediaRole = roleOf(want.role),
                        latency = profileOf(want.latency),
                        realtime = realtimeFor(want.latency),
                    ),
                ),
            )
        } catch (e: Exception) {
            log.warn("Could not create a system audio stream; falling back to the decoder's own line", e)
            null
        }
    }

    /**
     * The launcher's roles in libsound's terms.
     *
     * The desktop acts on this rather than displaying it: it routes by the role, decides what a
     * media key pauses and decides what ducks under what. libsound carries GAME as well, which is
     * not ours to claim: the game is a process of its own and makes its own sound.
     */
    internal fun roleOf(role: AudioRole): MediaRole = when (role) {
        AudioRole.Music -> MediaRole.MUSIC
        AudioRole.Video -> MediaRole.VIDEO
        AudioRole.Interface -> MediaRole.EVENT
        AudioRole.Notification -> MediaRole.NOTIFICATION
    }

    /**
     * The launcher's depths in libsound's terms.
     *
     * The mapping is here rather than in the contract on purpose: a depth is a trade the launcher
     * names in its own words, and which buffer a backend picks for it is that backend's business.
     */
    internal fun profileOf(latency: AudioLatency): LatencyProfile = when (latency) {
        AudioLatency.Low -> LatencyProfile.LOW
        AudioLatency.Balanced -> LatencyProfile.BALANCED
        AudioLatency.Relaxed -> LatencyProfile.RELAXED
    }

    /**
     * Whether the thread that writes this stream is asked to be promoted.
     *
     * Asked wherever a short path was asked for, and not otherwise. libsound says it plainly: at the low
     * profile this is the difference between asking for low latency and having it, because an ordinary JVM
     * thread competing with a compile or a game loop wakes late, and a late wake at that depth is an underrun.
     * A relaxed stream has two tenths of a second of slack and needs none of it.
     *
     * Best effort by contract, so a refusal is one line in libsound's log and the capability missing from the
     * sink, which is what the line below reads. Nothing here fails because a machine would not promote.
     */
    internal fun realtimeFor(latency: AudioLatency): Boolean = latency != AudioLatency.Relaxed

    private fun backendOrNull(): AudioBackend? = synchronized(lock) {
        if (attempted) return backend
        attempted = true
        backend = try {
            AudioBackends.open(identity.name)
        } catch (e: Exception) {
            log.warn("No system audio backend; falling back to the decoder's own line", e)
            null
        } catch (e: LinkageError) {
            // The same narrow catch the player makes around skinema, for the same reason: a Panama
            // binding whose system library will not load fails as an Error, and a launcher that
            // cannot reach libpulse should play through the fallback rather than refuse to start.
            log.warn("No system audio backend; falling back to the decoder's own line", e)
            null
        }
        backend?.let {
            log.info("System audio output ready: {}", it.javaClass.simpleName)
            releaseOnShutdown()
        }
        backend
    }

    /**
     * Gives the connection back when the process goes, which nothing else does.
     *
     * Registered at the moment a backend exists rather than at construction, which is the whole
     * reason it is here and not in a hook class of its own: this is opened on the first track, so a
     * launcher nobody played anything in should install nothing.
     *
     * Closing the backend releases every sink made from it, so a write parked against a device that
     * has stopped answering is freed rather than left for the process to take down with it.
     *
     * The lambdas are built now and not at shutdown, the same reason the layout flush gives: a
     * lambda's class loads when its first instance is made, and a hook that first reaches for its
     * own generated classes while the process is exiting cannot run at all if the image behind it
     * has been replaced.
     */
    private fun releaseOnShutdown() {
        val body: () -> Unit = { close() }
        val task = Runnable { val _ = runCatching(body) }
        val _ = runCatching { Runtime.getRuntime().addShutdownHook(Thread(task, "nexira-audio-output")) }
    }

    override fun close() {
        synchronized(lock) {
            val _ = runCatching { backend?.close() }
            backend = null
        }
    }

}

/**
 * skinema's seam on one side, libsound's sink on the other.
 *
 * The two contracts line up method for method, which is not luck: both were written around the same
 * question, how many frames the device has actually played, because that number is the clock a
 * player's whole timeline rides on. So this carries no state and corrects nothing.
 *
 * The shape is not assumed and not narrowed. skinema used to hand over a sample rate and nothing
 * else, so this built S16LE interleaved stereo from documentation and hoped. The whole format
 * crosses now, the encoding, the channel layout and the significant bits alike, and a shape
 * libsound will not take is refused rather than quietly replaced, because a refusal is how the
 * caller learns to ask for less.
 */
internal class SkinemaAdapter(private val sink: AudioSink) : PcmSink {

    override fun open(format: PcmFormat) {
        sink.open(
            AudioFormat(
                sampleRate = format.sampleRate,
                channels = format.channels,
                encoding = encodingOf(format.encoding),
                layout = layoutOf(format.layout),
                significantBits = format.significantBits,
            ),
        )
    }

    /**
     * The layout the decoder named, by the name both libraries take one under.
     *
     * Both sides speak FFmpeg's names, so this is a lookup rather than a mapping, and refusing a name libsound
     * cannot place is the whole point of it. The caller answers a refusal by asking again with a narrower shape
     * and stereo is the last rung, so an unplaceable layout costs the surround and never the sound.
     *
     * Passing the channel count alone, which is what this did, is the one thing the seam forbids. Six channels
     * is `5.1` or `5.1(side)` and they differ in whether the last pair is the rear or the sides: a sink told the
     * count picks the default for it, plays a film's rears through its sides, and looks from above exactly like a
     * sink that worked. The significant bits travel for the same reason. They are what lets a backend narrow a
     * sample safely, since nothing inside a 32-bit sample says whether the low eight bits are padding or signal.
     */
    private fun layoutOf(name: String): ChannelLayout =
        ChannelLayout.of(name) ?: throw AudioException("no channel layout is named $name")

    override fun write(data: ByteArray, offset: Int, length: Int) = sink.write(data, offset, length)

    override fun stop() = sink.stop()

    override fun start() = sink.start()

    override fun flush() = sink.flush()

    /**
     * The two enums are the same five members under two package names, so this is exhaustive on
     * purpose: a new encoding on either side should stop the compiler rather than fall through to a
     * silent default that plays noise.
     */
    private fun encodingOf(encoding: SkinemaEncoding): PcmEncoding = when (encoding) {
        SkinemaEncoding.U8    -> PcmEncoding.U8
        SkinemaEncoding.S16LE -> PcmEncoding.S16LE
        SkinemaEncoding.S32LE -> PcmEncoding.S32LE
        SkinemaEncoding.F32LE -> PcmEncoding.F32LE
        SkinemaEncoding.F64LE -> PcmEncoding.F64LE
    }

    override fun framePosition(): Long = sink.framePosition()

    override fun setVolume(volume: Float) = sink.setVolume(volume)

    /**
     * Idempotent on both sides: skinema's watchdog closes a sink to break a write that nothing will finish,
     * and the audio thread closes it again on its way out.
     *
     * What the stream ran dry of is said on the way out, and only when it did, so an ordinary track leaves no
     * line and a track that stuttered leaves the number. A backend that cannot count says so when it opens.
     */
    override fun close() {
        report()
        sink.close()
    }

    /**
     * What this stream actually got, said once, on the way out.
     *
     * On the way out and not on the way in, which is where this started and where both numbers were lies. A
     * depth is what the backend has queued, so before the first write it is zero whatever was granted, and a
     * promotion lands a moment after the stream opens, so a capability read at once says it was refused when
     * it was not. Measured against a stream that got both: the line said no depth and no promotion while the
     * library's own log, eighty milliseconds later, said the writer runs at real-time priority.
     *
     * A profile is a request and the graph's quantum is a floor under it, so the depth is a number only the
     * backend knows. None of this crosses the launcher's own contract today, which is how a launcher can drop
     * sound for weeks and leave nothing anywhere to read. Until the contract carries them, this says them.
     */
    private fun report() {
        val _ = runCatching {
            val missed = sink.underrunCount()
            log.info(
                "Audio stream closed: {} ms of depth, realtime {}, ran dry {}",
                sink.latencyNanos() / NANOS_PER_MS,
                if (Capability.REALTIME_THREAD in sink.capabilities) "granted" else "not granted",
                if (Capability.UNDERRUN_COUNT in sink.capabilities) "$missed time(s)" else "not counted by this backend",
            )
        }
    }

    private companion object {
        val log: org.slf4j.Logger = LoggerFactory.getLogger(SkinemaAdapter::class.java)
        const val NANOS_PER_MS = 1_000_000
    }
}
