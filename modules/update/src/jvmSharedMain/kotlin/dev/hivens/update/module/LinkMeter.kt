package dev.hivens.update.module

import dev.hivens.update.api.LinkQuality
import dev.hivens.update.api.LinkView

/**
 * Measures the line an update comes over from the bytes as they arrive: the speed over the last second, a smoothed
 * speed that does not jump with every burst, how often the line went quiet, and from those what kind of line it is.
 *
 * A pause longer than [gapMs] while bytes are owed counts as a drop: the downloader resumes after a break without
 * saying so, and a line that keeps doing that is unstable however fast it runs between the breaks.
 */
internal class LinkMeter(
    private val clock: () -> Long,
    private val gapMs: Long = 3_000L,
    private val slowBelow: Long = 256L * 1024,
) {
    private var windowStart = -1L
    private var windowBytes = 0L
    private var lastDone = 0L
    private var lastByteAt = -1L
    private var current = 0L
    private var smoothed = 0.0
    private var drops = 0

    /** Hears that [done] bytes of what is owed have arrived, counted from the start of the update. */
    @Synchronized
    fun at(done: Long) {
        val now = clock()
        if (windowStart < 0) {
            windowStart = now
            lastByteAt = now
            lastDone = done
            return
        }
        val delta = (done - lastDone).coerceAtLeast(0L)
        lastDone = done
        if (delta > 0) {
            if (now - lastByteAt > gapMs) drops++
            lastByteAt = now
        }
        windowBytes += delta
        val elapsed = now - windowStart
        if (elapsed >= 1_000L) {
            current = windowBytes * 1_000L / elapsed
            smoothed = if (smoothed == 0.0) current.toDouble() else smoothed * 0.8 + current * 0.2
            windowStart = now
            windowBytes = 0L
        }
    }

    /** The line as measured so far, with [left] bytes still owed. */
    @Synchronized
    fun view(left: Long): LinkView {
        val speed = smoothed.toLong()
        val quality = when {
            drops >= 3 -> LinkQuality.Unstable
            speed in 1 until slowBelow -> LinkQuality.Slow
            else -> LinkQuality.Good
        }
        return LinkView(
            bytesPerSecond = current,
            smoothedBytesPerSecond = speed,
            quality = quality,
            drops = drops,
            etaSeconds = if (speed > 0) left / speed else null,
        )
    }
}
