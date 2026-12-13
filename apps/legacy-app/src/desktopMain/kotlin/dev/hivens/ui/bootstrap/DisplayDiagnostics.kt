package dev.hivens.ui.bootstrap

import dev.hivens.machine.OS
import org.slf4j.LoggerFactory

/**
 * One line naming the session the launcher opened in, for a log somebody attaches to a report.
 *
 * It used to name the AWT toolkit as well, and asking for that was what STARTED AWT: the toolkit
 * lookup was the first `java.awt` class of the session and it brought up the X11 toolkit, its thread
 * and its own connection to the display, in a launcher whose windows are the windowing system's own.
 * What draws is named by the provider that draws it, which says its video driver as it comes up, so
 * nothing here has to ask a toolkit the launcher does not use.
 *
 * No-op outside Linux, where the session variables are the question.
 */
object DisplayDiagnostics {

    private val log = LoggerFactory.getLogger("Main")

    fun logEnvironment() {
        if (!OS.isLinux) return
        fun env(k: String) = System.getenv(k) ?: "<unset>"
        log.info(
            "Display: XDG_SESSION_TYPE={} XDG_CURRENT_DESKTOP={} WAYLAND_DISPLAY={} DISPLAY={}",
            env("XDG_SESSION_TYPE"), env("XDG_CURRENT_DESKTOP"),
            env("WAYLAND_DISPLAY"), env("DISPLAY"),
        )
    }
}
