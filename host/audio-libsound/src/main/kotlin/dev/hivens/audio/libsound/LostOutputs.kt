package dev.hivens.audio.libsound

import dev.hivens.libsound.AudioDevice
import dev.hivens.libsound.DeviceId
import dev.hivens.libsound.StreamDirection
import org.slf4j.LoggerFactory
import java.util.concurrent.Future

/**
 * Works out from the list of devices that an output which was sounding is gone, and says it to [lost]. The library only says
 * that something about the devices moved.
 *
 * An output was sounding if it was the default one, or if the server had it awake. The second is for a chain: with an effects
 * processor the default is an output that is not hardware and stays, and the headphones behind it are only awake. Whether one is
 * awake changes with no word from the library, so the list is read again a while after anything that wakes one.
 *
 * Every call comes on the one thread [later] runs its work on.
 */
internal class LostOutputs(
    private val devices: () -> List<AudioDevice>,
    private val later: (delayMs: Long, work: () -> Unit) -> Future<*>,
    private val lost: () -> Unit,
) {
    private var known: Map<DeviceId, AudioDevice> = emptyMap()
    private var settled: Future<*>? = null

    /** Something moved: a device came or went, or a stream was opened, which wakes one. */
    fun look() {
        read()
        val _ = settled?.cancel(false)
        settled = later(AWAKE_MS, ::read)
    }

    private fun read() {
        val now = devices().filter { it.direction == StreamDirection.PLAYBACK && !it.isMonitor }.associateBy { it.id }
        // A server that does not answer lists nothing, and that is no loss of every output it had.
        if (now.isEmpty()) return
        val gone = known.filterKeys { it !in now }.values.filter(::sounded).map { it.id }
        known = now
        // Bluetooth headphones that change their profile go and come back, and nobody took them off.
        if (gone.isEmpty()) return
        val _ = later(RETURNS_MS) { said(gone) }
    }

    private fun said(gone: List<DeviceId>) {
        val now = devices().mapTo(HashSet()) { it.id }
        val left = gone.filter { it !in now }
        if (left.isEmpty()) return
        log.info("An output that was sounding is gone: {}", left)
        lost()
    }

    /** A backend that reads nothing of a device leaves its volume null, and then a device it calls awake may be anything. */
    private fun sounded(device: AudioDevice): Boolean = device.isDefault || (device.volume != null && !device.isSuspended)

    internal companion object {
        private val log = LoggerFactory.getLogger(LostOutputs::class.java)

        /** Longer than a stream takes to reach its output through a chain. */
        const val AWAKE_MS = 3_000L

        /** Short enough that the speakers are heard for a moment at most. */
        const val RETURNS_MS = 300L
    }
}
