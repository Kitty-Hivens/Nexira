package dev.hivens.mottie

import dev.hivens.app.windows.AppWindow
import dev.hivens.launcher.CrashReporter
import dev.hivens.launcher.platform.PlatformPaths
import dev.hivens.toolkit.compose.ComposeUi
import org.slf4j.LoggerFactory
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * What is done when something throws that nobody caught: it is written down, in the log and as a report beside
 * Andromeda's, and an interface that fell over is drawn anew in the window that stayed. One that keeps falling over is
 * not: the window closes then, rather than blink for ever.
 */
class Falls(private val reporter: CrashReporter, private val clock: TimeSource = TimeSource.Monotonic) {
    private val fell = ArrayDeque<TimeMark>()

    /** Takes what any thread throws from here on. */
    fun watch() = Thread.setDefaultUncaughtExceptionHandler { thread, thrown ->
        log.error("Nobody caught what was thrown on '{}'", thread.name, thrown)
        report(thrown, thread)
    }

    /** The interface of [window] threw [crash], and [anew] is another to put in its place. */
    fun drawAnew(window: AppWindow<ComposeUi>, crash: Throwable, anew: () -> ComposeUi) {
        report(crash, Thread.currentThread())
        if (mayTryAgain()) window.reopen(anew()) else log.error("The interface fell over {} times in a minute, so it is left at that", AT_MOST + 1)
    }

    /** Whether one more fall is still few enough of them. */
    internal fun mayTryAgain(): Boolean {
        while (fell.firstOrNull()?.let { it.elapsedNow() > WITHIN } == true) fell.removeFirst()
        fell.addLast(clock.markNow())
        return fell.size <= AT_MOST
    }

    private fun report(thrown: Throwable, thread: Thread) {
        runCatching { reporter.saveToDisk(reporter.generate(thrown, thread)) }
            .onSuccess { log.error("The report is at {}", it) }
            .onFailure { log.error("The report could not be written", it) }
    }

    internal companion object {
        const val AT_MOST = 3
        val WITHIN = 1.minutes
        private val log = LoggerFactory.getLogger(Falls::class.java)!!

        fun of(paths: PlatformPaths) = Falls(CrashReporter(paths))
    }
}
