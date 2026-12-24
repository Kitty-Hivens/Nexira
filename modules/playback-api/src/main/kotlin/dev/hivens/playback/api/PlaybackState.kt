package dev.hivens.playback.api

/**
 * What a playback is doing. It changes when something happens, not as time passes: the position of now is
 * `playhead.at(System.nanoTime())`.
 */
data class PlaybackState(
    val source: PlaybackSource,
    val phase: PlaybackPhase = PlaybackPhase.Opening,
    val playhead: Playhead = Playhead(),
    /** Null while unknown, and for a live source. */
    val durationMs: Long? = null,
    /** Whether the source goes on by itself, a stream with no end: it cannot be paused or moved. */
    val live: Boolean = false,
    /** The file's own tags, by the names its container gives them. Empty until it is open. */
    val tags: Map<String, String> = emptyMap(),
    val cover: Picture? = null,
    /** Why it cannot be played, where [phase] is Failed. */
    val failure: Throwable? = null,
)

enum class PlaybackPhase { Opening, Playing, Paused, Ended, Failed }

/** A cover as it is stored in the file, a PNG or a JPEG. Compared by identity, since one can be megabytes. */
class Picture(val bytes: ByteArray)

/**
 * Where the player was at [atNanos] of [System.nanoTime], and whether it has been moving since. A reader works out the
 * position of now with [at], so nothing is published as time passes.
 */
data class Playhead(
    val positionMs: Long = 0L,
    val atNanos: Long = 0L,
    val running: Boolean = false,
    val rate: Float = 1f,
    /**
     * Grows when the position moved other than by playing: a seek, another track, a lap. A reader that keeps a position
     * of its own, the desktop's media session, is told by it to take this one.
     */
    val jump: Int = 0,
) {
    /** The position at [nowNanos] of [System.nanoTime], in milliseconds. Not held to the duration. */
    fun at(nowNanos: Long): Long =
        if (running) positionMs + ((nowNanos - atNanos).coerceAtLeast(0L) * rate.toDouble() / NANOS_PER_MS).toLong() else positionMs

    private companion object {
        const val NANOS_PER_MS = 1_000_000.0
    }
}
