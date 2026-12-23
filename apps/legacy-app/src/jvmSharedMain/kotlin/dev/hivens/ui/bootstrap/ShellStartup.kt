package dev.hivens.ui.bootstrap

import kotlinx.coroutines.CancellationException
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger("ShellStartup")

/** Which of the window's companions the session brings up, read from settings once at bring-up. */
data class StartupPolicy(
    val trayEnabled: Boolean,
    val notifierEnabled: Boolean,
)

/**
 * What the desktop shell does once, on the way up: bring the tray and the notifier online.
 *
 * The parts that touch a process-wide singleton, the tray library and the notifier, arrive as functions rather than as
 * the objects themselves, so the sequence can be run against fakes.
 *
 * Order, and why:
 *  1. Tray and notifier first, because the window's close path asks the tray whether hiding is possible.
 *  2. If the tray did not come up, put the window back on screen: a person who closed to the tray during init would
 *     otherwise be left with a running process and no reachable window.
 */
class ShellStartup(
    private val policy: StartupPolicy,
    private val bringUpTray: suspend (icon: ByteArray) -> Unit,
    private val bringUpNotifier: suspend (icon: ByteArray) -> Unit,
    private val readIcon: suspend (path: String) -> ByteArray,
    private val trayIsSupported: () -> Boolean,
    private val showWindow: () -> Unit,
) {

    suspend fun run(windowVisible: () -> Boolean) {
        bringUpTrayAndNotifier()
        if (!trayIsSupported() && !windowVisible()) showWindow()
    }

    /**
     * Tray and notifier off one icon, falling back to the second asset when the first cannot be read. The fallback
     * covers a packaging slip rather than a runtime condition, so a failure of both is logged and swallowed: no tray is
     * a degraded launcher, not a dead one.
     */
    private suspend fun bringUpTrayAndNotifier() {
        try {
            bringUp(readIcon(PRIMARY_ICON))
        } catch (e: CancellationException) {
            throw e
        } catch (first: Exception) {
            log.warn("Tray/notifier bring-up failed on the primary icon; retrying with the fallback", first)
            try {
                bringUp(readIcon(FALLBACK_ICON))
            } catch (e: CancellationException) {
                throw e
            } catch (second: Exception) {
                log.warn("Tray/notifier unavailable this session", second)
            }
        }
    }

    private suspend fun bringUp(icon: ByteArray) {
        if (policy.trayEnabled) bringUpTray(icon)
        if (policy.notifierEnabled) bringUpNotifier(icon)
    }

    private companion object {
        const val PRIMARY_ICON = "drawable/favicon.png"
        const val FALLBACK_ICON = "drawable/icon.png"
    }
}
