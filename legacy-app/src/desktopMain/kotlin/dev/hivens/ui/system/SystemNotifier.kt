package dev.hivens.ui.system

import dev.hivens.libnotify.Notification
import dev.hivens.libnotify.NotificationAction
import dev.hivens.libnotify.NotificationEvent
import dev.hivens.libnotify.Notifier
import dev.hivens.libnotify.NotifierConfig
import dev.hivens.libnotify.Subscription
import dev.hivens.libnotify.Urgency
import org.slf4j.LoggerFactory

/**
 * OS-level desktop notifications via libnotify (`dev.hivens:libnotify`) --
 * freedesktop Notifications over D-Bus on Linux, WinRT toast on Windows,
 * NSUserNotification on macOS. Pure Project Panama, same binding family as
 * [dev.hivens.tray.TrayController].
 *
 * Distinct from the in-app [dev.hivens.ui.notifications.NotificationCenter]: those
 * render inside the launcher window and vanish with it. These post to the
 * desktop's own notification surface and stay visible while the window is
 * hidden -- which is exactly what the "minimized to tray" hint needs.
 *
 * Currently drives a single message (the one-time tray hint), but kept as a
 * general manager mirroring [dev.hivens.tray.TrayController] so future OS
 * notifications (download done, update ready) have a home.
 *
 * Lifecycle: [init] once after the services and strings are ready; [shutdown] on exit.
 * The two run against each other on a shell restart after a crash, the old
 * composition shutting down while the new one starts, and they are ordered the
 * way the tray orders its own (see [lifecycle]).
 * No-throw: a missing notification daemon degrades to "no banner", never a
 * crash -- [isSupported] stays false and [notifyTrayHint] returns false.
 */
object SystemNotifier {

    private val logger = LoggerFactory.getLogger("SystemNotifier")

    enum class State { NOT_STARTED, INITIALIZING, READY, FAILED }

    @Volatile
    private var state: State = State.NOT_STARTED

    @Volatile private var notifier: Notifier? = null
    @Volatile private var subscription: Subscription? = null

    /**
     * Installing a notifier and taking it down happen under this, and [generation]
     * says whether the install still stands, as in the tray controller.
     *
     * Creating one reaches the notification daemon and runs outside the lock, and
     * the state used to stay NOT_STARTED while it did. A shutdown landing in the
     * middle cleared the fields that init then filled, and a second init started
     * its own connection over the first: either way a D-Bus connection and its
     * event subscription stayed open for the rest of the process with nothing
     * left to close them.
     */
    private val lifecycle = Any()
    private var generation = 0

    /** How a notifier is made. A seam for tests, which cannot reach a daemon. */
    internal var factory: (NotifierConfig) -> Notifier? = { Notifier.create(it) }

    /**
     * Restore-the-window callback, fired when the user clicks the hint banner
     * or its action button. Runs on libnotify's dispatch thread -- the
     * implementation hops to the UI thread itself (mirrors
     * [dev.hivens.tray.TrayController.onShowWindow]).
     */
    var onShowWindow: (() -> Unit)? = null

    /** True only when a desktop notification backend is live. */
    val isSupported: Boolean get() = state == State.READY

    private const val ACTION_SHOW = "show"
    private const val TAG_TRAY_HINT = "tray-hint"

    /**
     * @param appName Source name shown by the desktop (freedesktop `app_name`).
     * @param appId   Windows Application User Model ID; ignored on Linux/macOS.
     *                Toasts need it registered, which a plain launcher install
     *                may lack -- the hint then silently no-ops on Windows, which
     *                is acceptable for an onboarding hint.
     * @param iconBytes App icon (PNG) used as the notification image.
     */
    fun init(appName: String, appId: String, iconBytes: ByteArray) {
        val mine = synchronized(lifecycle) {
            if (state != State.NOT_STARTED) return
            state = State.INITIALIZING
            generation
        }
        try {
            val n = factory(
                NotifierConfig(appName = appName, appId = appId, defaultIconBytes = iconBytes),
            ) ?: run {
                logger.info("libnotify Notifier.create returned null -- no notification daemon on this session")
                synchronized(lifecycle) { if (generation == mine) state = State.FAILED }
                return
            }
            synchronized(lifecycle) {
                if (generation != mine) {
                    // Shut down while the daemon was being reached: this one is nobody's.
                    val _ = runCatching { n.close() }
                    return
                }
                notifier = n
                subscription = n.onEvent { event ->
                    when (event) {
                        // A click on the banner body, or on the "Show window" action,
                        // both mean "bring the launcher back".
                        is NotificationEvent.Activated -> onShowWindow?.invoke()
                        is NotificationEvent.ActionInvoked ->
                            if (event.actionId == ACTION_SHOW) onShowWindow?.invoke()
                        is NotificationEvent.Dismissed -> Unit
                    }
                }
                state = State.READY
            }
            logger.info("SystemNotifier initialized via libnotify (caps={})", n.capabilities)
        } catch (t: Throwable) {
            synchronized(lifecycle) { if (generation == mine) state = State.FAILED }
            logger.error("Failed to initialize SystemNotifier", t)
        }
    }

    /**
     * Post the one-time "still running in the tray" hint. Returns true if the
     * backend accepted it. Offers a "Show window" action where the platform
     * supports actions; a backend without actions just shows the text. The
     * fixed [TAG_TRAY_HINT] tag means a stale prior hint is replaced rather
     * than stacked, should this ever fire twice.
     */
    fun notifyTrayHint(title: String, body: String, showLabel: String): Boolean {
        val n = notifier ?: return false
        val handle = n.notify(
            Notification(
                title = title,
                body = body,
                urgency = Urgency.NORMAL,
                actions = listOf(NotificationAction(id = ACTION_SHOW, label = showLabel)),
                tag = TAG_TRAY_HINT,
            ),
        )
        return handle != null
    }

    fun shutdown() {
        synchronized(lifecycle) {
            generation++
            val _ = runCatching { subscription?.close() }
            val _ = runCatching { notifier?.close() }
            notifier = null
            subscription = null
            onShowWindow = null
            state = State.NOT_STARTED
        }
    }
}
