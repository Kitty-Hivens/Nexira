package dev.hivens.tray

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import java.io.InputStream
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * The launcher's system-tray seam. One implementation ([LibTrayController],
 * backed by `dev.hivens:libtray`) ships today; the interface keeps the UI free
 * of the native tray types and lets tests substitute a no-op tray.
 *
 * The tray is deliberately a thin window-and-status surface: it raises the
 * window, opens the console and quits, and it reflects the running-game state in
 * its tooltip. It does NOT launch games -- every menu action is an instant,
 * in-process window operation, so the tray never blocks on auth, network or the
 * launch pipeline. This module's dependencies enforce that: `:client-tray`
 * cannot see the launch engine or auth.
 *
 * Lifecycle: [init] once after the localized [TrayStrings] are resolved;
 * [setGameStatus] / [updateStrings] any time; [shutdown] on teardown
 * (idempotent). Callbacks fire on libtray's own event thread -- the consumer is
 * responsible for hopping to the UI thread.
 */
interface TrayController {

    /**
     * Whether the icon is up and the desktop has a place that shows it. It changes as the launcher runs: a panel starts
     * later than the launcher, is restarted, or goes for good. An icon in a folded part of the panel counts as shown.
     */
    val shown: StateFlow<Boolean>

    /** [shown] as it is now. What may hide the last window asks this. */
    val isSupported: Boolean get() = shown.value

    /**
     * True when [isSupported], OR while the tray is still initializing. Close-request handlers use
     * this (not [isSupported]) so they prefer "hide to tray" over "quit" while
     * libtray is still settling its D-Bus / SNI registration -- killing the
     * launcher because the tray library is taking its time would be wrong when
     * the user's intent was clearly "minimize".
     */
    val canBeReady: Boolean

    var onShowWindow: (() -> Unit)?
    var onShowConsole: (() -> Unit)?
    var onExit: (() -> Unit)?

    /**
     * @param iconStream Tray icon bytes (PNG). Read once into memory for libtray.
     * @param strings    Localized menu labels.
     * @param appName    The tray-host-visible title (hover tooltip prefix).
     */
    fun init(iconStream: InputStream, strings: TrayStrings, appName: String)

    /** Republish the menu + tooltip after a runtime locale switch. */
    fun updateStrings(strings: TrayStrings)

    /** Reflect the running-game state in the tooltip. */
    fun setGameStatus(running: Boolean, serverName: String? = null)

    /** Tear the tray icon down. Idempotent. */
    fun shutdown()
}

/** Localized tray labels. */
data class TrayStrings(
    val statusIdle: String,
    val statusRunning: String,
    val show: String,
    /** Null leaves the console out of the menu, for an application that has none. */
    val console: String?,
    val exit: String,
)

/**
 * Calls [back] when a window has been [away] with no icon on the desktop to bring it back by, for as long as [grace]:
 * the panel went, or the tray it was put away into never came up. A panel that restarts is back sooner than that, and
 * the window stays where it was put. Runs until it is cancelled.
 */
suspend fun TrayController.bringBack(away: Flow<Boolean>, grace: Duration = PANEL_RESTART, back: () -> Unit) =
    combine(away, shown) { gone, icon -> gone && !icon }.distinctUntilChanged().collectLatest { stranded ->
        if (stranded) {
            delay(grace)
            back()
        }
    }

/** Longer than a panel takes to start again, and than a tray takes to come up. */
private val PANEL_RESTART = 10.seconds
