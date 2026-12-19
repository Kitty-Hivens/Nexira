package dev.hivens.tray

import dev.hivens.libtray.Tray
import dev.hivens.libtray.TrayBuilder
import dev.hivens.libtray.TrayEvent
import dev.hivens.libtray.TrayMenu
import dev.hivens.libtray.TrayMenuItem
import dev.hivens.libtray.TraySubscription
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.slf4j.LoggerFactory
import java.io.InputStream

/**
 * [TrayController] backed by libtray (`dev.hivens:libtray`), a Project-Panama-
 * only replacement for dorkbox/SystemTray. The host renders the menu via
 * DBusMenu on Linux / Shell_NotifyIcon on Windows / NSMenu on macOS -- we
 * publish the layout, the desktop draws it.
 *
 * The [State] machine distinguishes NOT_STARTED / INITIALIZING / READY / FAILED
 * so the close-request handler can prefer "hide to tray" over "quit" while
 * libtray is still bringing up its D-Bus / Shell_NotifyIcon registration (which
 * can take 0.5-3s). The volatile flags are read from the AWT thread while [init]
 * runs on an IO dispatcher.
 */
class LibTrayController : TrayController {

    private val logger = LoggerFactory.getLogger("TrayController")

    private enum class State { NOT_STARTED, INITIALIZING, READY, FAILED }

    @Volatile
    private var state: State = State.NOT_STARTED

    // Written by init on an IO thread and by the shell on the UI thread, read by
    // both, so each is published like the state above.
    @Volatile private var tray: Tray? = null
    @Volatile private var strings: TrayStrings? = null
    @Volatile private var appName: String = "Nexira"
    @Volatile private var subscription: TraySubscription? = null

    /**
     * Installing a tray and taking it down happen under this, and [generation] says
     * whether the install still stands. Creating the tray takes seconds and runs
     * outside it, so a shutdown can land in the middle: it used to clear a handle
     * that init then assigned, leaving the icon registered with nothing to remove it.
     */
    private val lifecycle = Any()
    private var generation = 0

    @Volatile private var gameRunning: Boolean = false
    @Volatile private var gameServerName: String? = null

    private val _shown = MutableStateFlow(false)
    override val shown: StateFlow<Boolean> = _shown.asStateFlow()
    override val canBeReady: Boolean get() = state == State.INITIALIZING || isSupported

    override var onShowWindow: (() -> Unit)? = null
    override var onShowConsole: (() -> Unit)? = null
    override var onExit: (() -> Unit)? = null

    private companion object {
        const val ID_SHOW    = "show"
        const val ID_CONSOLE = "console"
        const val ID_EXIT    = "exit"
    }

    override fun init(iconStream: InputStream, strings: TrayStrings, appName: String) {
        this.strings = strings
        this.appName = appName
        val mine = synchronized(lifecycle) {
            if (state != State.NOT_STARTED) return
            state = State.INITIALIZING
            generation
        }
        try {
            val iconBytes = iconStream.readAllBytes()
            val builder = TrayBuilder(
                title = appName,
                iconBytes = iconBytes,
                tooltip = "$appName | ${strings.statusIdle}",
                menu = buildMenu(strings),
            )
            val t = Tray.create(builder) ?: run {
                logger.warn("libtray created no tray icon on this session")
                synchronized(lifecycle) { if (generation == mine) state = State.FAILED }
                return
            }
            synchronized(lifecycle) {
                if (generation != mine) {
                    // Shut down while the host was being reached: this tray is nobody's.
                    val _ = runCatching { t.close() }
                    return
                }
                tray = t
                subscription = t.onEvent { event ->
                    when (event) {
                        // Left click -> restore window. Standard tray-icon behaviour.
                        is TrayEvent.Activated -> onShowWindow?.invoke()
                        is TrayEvent.MenuItemSelected -> dispatchMenu(event.id)
                        is TrayEvent.HostChanged -> hostChanged(event.hasHost, mine)
                        else -> Unit
                    }
                }
                // Asked after subscribing, so a host that came or went in between is in one of the two.
                _shown.value = t.hasHost
                state = State.READY
            }
            if (!isSupported) logger.warn("The icon is up and nothing on this desktop shows it")
            // What was set while the icon was being made found no tray to go to.
            if (this.strings !== strings) rebuildMenu()
            this.strings?.let { t.setTooltip(tooltip(it)) }
            logger.info("Tray initialized via libtray (title='{}')", appName)
        } catch (t: Throwable) {
            synchronized(lifecycle) { if (generation == mine) state = State.FAILED }
            logger.error("Failed to initialize the tray", t)
        }
    }

    private fun hostChanged(hasHost: Boolean, mine: Int) {
        synchronized(lifecycle) { if (generation == mine) _shown.value = hasHost }
        logger.info(if (hasHost) "The desktop shows the tray icon" else "The desktop no longer shows the tray icon")
    }

    private fun dispatchMenu(id: String) {
        when (id) {
            ID_SHOW    -> onShowWindow?.invoke()
            ID_CONSOLE -> onShowConsole?.invoke()
            ID_EXIT    -> onExit?.invoke()
        }
    }

    override fun updateStrings(strings: TrayStrings) {
        this.strings = strings
        rebuildMenu()
        tray?.setTooltip(tooltip(strings))
    }

    override fun setGameStatus(running: Boolean, serverName: String?) {
        gameRunning = running
        gameServerName = serverName
        // Status surfaces in the tooltip only -- the menu is identical whether a
        // game runs or not, so there is nothing to rebuild here.
        val s = strings ?: return
        tray?.setTooltip(tooltip(s))
    }

    private fun tooltip(s: TrayStrings): String {
        val statusPart = when {
            gameRunning && gameServerName != null -> gameServerName!!
            gameRunning -> s.statusRunning
            else        -> s.statusIdle
        }
        return "$appName | $statusPart"
    }

    private fun rebuildMenu() {
        val s = strings ?: return
        tray?.setMenu(buildMenu(s))
    }

    private fun buildMenu(s: TrayStrings): TrayMenu = TrayMenu(
        listOfNotNull(
            TrayMenuItem.Standard(id = ID_SHOW,    label = s.show),
            s.console?.let { TrayMenuItem.Standard(id = ID_CONSOLE, label = it) },
            TrayMenuItem.Separator,
            TrayMenuItem.Standard(id = ID_EXIT,    label = s.exit),
        ),
    )

    override fun shutdown() {
        synchronized(lifecycle) {
            generation++
            val _ = runCatching { subscription?.close() }
            val _ = runCatching { tray?.close() }
            tray = null
            subscription = null
            gameRunning = false
            gameServerName = null
            _shown.value = false
            state = State.NOT_STARTED
        }
    }
}
