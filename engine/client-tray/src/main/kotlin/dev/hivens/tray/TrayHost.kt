package dev.hivens.tray

import org.slf4j.LoggerFactory
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Whether something on the desktop shows tray icons.
 *
 * On Linux an icon is registered with the owner of a bus name, and a session without one, a compositor with no panel,
 * still gives libtray a live icon that is drawn nowhere. [monitor] starts the program that follows the owner of that
 * name, which says it at once and again with every change, a panel started later or restarted among them.
 *
 * Null, or a monitor that cannot start or ends, leaves the question unanswered, and then the icon is taken to be shown.
 */
internal class TrayHost(private val monitor: (() -> Process)?) : AutoCloseable {

    private val log = LoggerFactory.getLogger(TrayHost::class.java)
    private val answered = CountDownLatch(1)

    @Volatile
    private var process: Process? = null

    @Volatile
    private var closed = false

    @Volatile
    var present: Boolean = true
        private set

    /** Starts following the host and waits for the first answer, for no longer than [waitMs]. */
    fun follow(waitMs: Long = FIRST_ANSWER_MS) {
        val start = monitor ?: return
        val started = runCatching(start).getOrElse {
            log.debug("the tray host cannot be followed", it)
            return
        }
        process = started
        if (closed) started.destroyForcibly()
        thread(isDaemon = true, name = "tray-host") {
            val _ = runCatching { started.inputStream.bufferedReader().forEachLine(::heard) }
            present = true
            answered.countDown()
        }
        answered.await(waitMs, TimeUnit.MILLISECONDS)
    }

    private fun heard(line: String) {
        val now = ownedIn(line) ?: return
        if (now != present) log.info(if (now) "A tray host is there" else "No tray host is there, so the icon is shown nowhere")
        present = now
        answered.countDown()
    }

    override fun close() {
        closed = true
        process?.destroyForcibly()
    }

    internal companion object {
        private const val FIRST_ANSWER_MS = 1_000L

        /** The name every tray host in use owns, and the one libtray registers with first. */
        private const val WATCHER = "org.kde.StatusNotifierWatcher"

        /** The host of this session, followed where icons are shown through the bus. */
        fun ofSession(): TrayHost {
            val os = System.getProperty("os.name", "").lowercase()
            if ("linux" !in os && "bsd" !in os) return TrayHost(null)
            return TrayHost {
                ProcessBuilder("gdbus", "monitor", "--session", "--dest", WATCHER)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start()
            }
        }

        /** What a line of the monitor says of the name's owner, or null where it speaks of something else. */
        fun ownedIn(line: String): Boolean? = when {
            !line.startsWith("The name $WATCHER ") -> null
            " is owned by " in line -> true
            "does not have an owner" in line -> false
            else -> null
        }
    }
}
