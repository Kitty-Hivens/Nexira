package dev.hivens.audio.libsound

import dev.hivens.app.information.api.AppInformation
import dev.hivens.audio.api.AudioLatency
import dev.hivens.audio.api.AudioOutput
import dev.hivens.audio.api.AudioRole
import dev.hivens.audio.api.AudioStream
import dev.hivens.libsound.AudioBackend
import dev.hivens.libsound.AudioSink
import dev.hivens.libsound.Capability
import dev.hivens.libsound.LatencyProfile
import dev.hivens.libsound.MediaRole
import dev.hivens.libsound.SinkConfig
import dev.hivens.libsound.audio.AudioBackends
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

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

    @Volatile
    private var outputs: LostOutputs? = null
    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    private val reader: ScheduledExecutorService by lazy {
        Executors.newSingleThreadScheduledExecutor { work -> Thread(work, "nexira-audio-outputs").apply { isDaemon = true } }
    }
    private val lock = Any()

    /**
     * A sink for one track, or null to let the decoder open its own line.
     *
     * The backend is opened on the first call rather than at construction: it is a connection to
     * the sound server, and a launcher that never plays anything has no business holding one.
     */
    override fun open(want: AudioStream): AudioSink? {
        val open = backendOrNull() ?: return null
        return try {
            looking { it.look() }
            ReportedSink(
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

    override fun onLost(handler: () -> Unit): AutoCloseable {
        // Each its own object, so the same handler given twice ends once at a time.
        val told = { handler() }
        listeners += told
        return AutoCloseable { listeners -= told }
    }

    /** Reads the devices off every caller's thread, since a read is a round trip to the server. */
    private fun looking(work: (LostOutputs) -> Unit) {
        val outputs = outputs ?: return
        val _ = runCatching { reader.execute { guarded { work(outputs) } } }
    }

    private fun follow(open: AudioBackend) {
        if (Capability.DEVICE_EVENTS !in open.capabilities) return
        outputs = LostOutputs(
            devices = open::devices,
            later = { delay, work -> reader.schedule({ guarded(work) }, delay, TimeUnit.MILLISECONDS) },
            lost = { for (told in listeners) guarded(told) },
        )
        val _ = open.onDevicesChanged { looking { it.look() } }
        looking { it.look() }
    }

    private fun guarded(work: () -> Unit) {
        try {
            work()
        } catch (e: Exception) {
            log.warn("Following the outputs failed", e)
        }
    }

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
            follow(it)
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
            if (outputs != null) reader.shutdownNow()
            outputs = null
            val _ = runCatching { backend?.close() }
            backend = null
        }
    }

}

/**
 * [sink], saying once on its close what the stream got: its latency, whether its writer was promoted, and how often it
 * ran dry. On the close, since before the first write the latency is zero whatever was granted, and a promotion lands
 * a moment after the open.
 */
internal class ReportedSink(private val sink: AudioSink) : AudioSink by sink {
    private val reported = AtomicBoolean(false)

    override fun close() {
        // A sink may be closed twice, by a watchdog and by its owner.
        if (sink.isOpen && reported.compareAndSet(false, true)) report()
        sink.close()
    }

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
        val log: Logger = LoggerFactory.getLogger(ReportedSink::class.java)
        const val NANOS_PER_MS = 1_000_000
    }
}
