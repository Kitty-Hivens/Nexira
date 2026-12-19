package dev.hivens.launch

/**
 * The seconds a game was played, read in steps off a clock that does not jump.
 *
 * Each [take] answers the whole seconds since the one before it and keeps the part of a second left over for the
 * next. A gap far longer than [tickNanos], the step the caller reads at, is a machine that slept rather than one that
 * played, and none of it is counted: the wall clock it used to be read off added a laptop's night and whatever a clock
 * set anew was moved by. Where the clock itself stands still in sleep, as a monotonic one does on Linux and macOS, the
 * gap is short and nothing changes.
 */
internal class PlayClock(startNanos: Long, private val tickNanos: Long) {
    private var last = startNanos
    private var carried = 0L

    /** The whole seconds played since the last take, read at [nowNanos]. */
    @Synchronized
    fun take(nowNanos: Long): Long {
        val gap = nowNanos - last
        last = nowNanos
        if (gap <= 0) return 0
        if (gap > tickNanos * SLEPT_AFTER_TICKS) {
            carried = 0
            return 0
        }
        carried += gap
        val seconds = carried / NANOS_PER_SECOND
        carried -= seconds * NANOS_PER_SECOND
        return seconds
    }

    private companion object {
        /** Ticks that can pass unread before the gap is taken for sleep: a busy machine can be late by one or two. */
        const val SLEPT_AFTER_TICKS = 3
        const val NANOS_PER_SECOND = 1_000_000_000L
    }
}
