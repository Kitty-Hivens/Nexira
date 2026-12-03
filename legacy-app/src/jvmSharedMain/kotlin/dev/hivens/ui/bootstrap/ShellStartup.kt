package dev.hivens.ui.bootstrap

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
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
 *
 * The packs' own work on the way up is [PackStartup]'s, which runs with the process and not with the shell.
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

/**
 * What the packs need on the way up, run once with the process whatever the interface draws: an update a hard crash
 * interrupted is repaired, and then, where [autoUpdate] allows, the auto-update pass runs.
 *
 * Recovery runs regardless of the auto-update opt-in: an interrupted update leaves a half-applied instance, which has to
 * be repaired before anything else touches it. One coroutine, so the pass waits for it. The mutation lock makes the two
 * exclusive and says nothing about which goes first, and when the pass got there first the recovery restored an older
 * snapshot over the update that had just landed.
 */
class PackStartup(
    private val autoUpdate: Boolean,
    private val recoverInterrupted: suspend () -> Unit,
    private val autoUpdatePacks: suspend () -> Unit,
) {
    /** Starts on [scope], which outlives any interface drawn and goes with the process. */
    fun start(scope: CoroutineScope) {
        scope.launch {
            val recovered = try {
                recoverInterrupted()
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.error("Interrupted-update recovery failed, so the auto-update pass is skipped this session", e)
                false
            }
            // Not over an instance recovery could not vouch for: an update applied on top of a half-rolled-back one is
            // a third state nobody can undo.
            if (recovered && autoUpdate) autoUpdatePacks()
        }
    }
}
