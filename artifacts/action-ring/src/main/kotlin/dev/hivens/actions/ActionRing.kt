package dev.hivens.actions

import java.time.Instant

/**
 * The last [CAPACITY] things the person or the launcher did, for a crash report and a diagnostic bundle to say what led
 * up to it. Record at an action's boundary: a launch, a sign-in, a sync, a game that ended. From any thread.
 *
 * An entry ends up in a file people send away, so it names no account. It is redacted there, not here.
 */
object ActionRing {

    /** Last 64 actions: covers one launch attempt plus earlier failed attempts. */
    const val CAPACITY: Int = 64

    data class Entry(
        val timestamp: Instant,
        val text: String,
    )

    /** When this process first touched the ring, which its start does. */
    val since: Instant = Instant.now()

    private val lock = Any()
    private val ring = ArrayDeque<Entry>(CAPACITY)

    fun record(text: String) {
        val entry = Entry(Instant.now(), text)
        synchronized(lock) {
            if (ring.size >= CAPACITY) ring.removeFirst()
            ring.addLast(entry)
        }
    }

    /** Current snapshot, oldest-first. Cheap defensive copy. */
    fun snapshot(): List<Entry> = synchronized(lock) { ring.toList() }

    /** For tests alone, which are in other projects. Called anywhere else it erases the trail when it is needed. */
    fun clear() = synchronized(lock) { ring.clear() }
}
