// The shell feeds the window's input, which is the host's to do.
@file:OptIn(HostApi::class)

package dev.hivens.ui

import dev.hivens.notices.api.NotifAction
import dev.hivens.ui.host.hostService
import dev.hivens.ui.host.HostGraph
import dev.hivens.ui.theme.ProvideInterfaceText
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.WindowState
import coil3.disk.directory
import dev.hivens.config.Branding
import dev.hivens.core.api.interfaces.IPackRepository
import dev.hivens.core.api.interfaces.ISettingsService
import dev.hivens.core.data.ModuleId
import java.nio.file.Path
import dev.hivens.update.WholeFileUpdateLeftovers
import dev.hivens.core.data.NewerBuildData
import dev.hivens.core.data.PackOrigin
import dev.hivens.core.data.ReadOnlyReason
import dev.hivens.core.data.ReadOnlyStore
import dev.hivens.core.data.SessionData
import dev.hivens.core.diag.ActionRing
import dev.hivens.core.launch.LaunchState
import dev.hivens.i18n.api.LocalTranslator
import dev.hivens.i18n.api.Strings
import dev.hivens.launcher.bootstrap.LauncherBootstrap
import dev.hivens.launcher.launch.LauncherController
import dev.hivens.launcher.legacy.RetiredClientScanner
import dev.hivens.launcher.network.ServerProtocolConfig
import dev.hivens.launcher.platform.AppRelauncher
import dev.hivens.tray.TrayController
import dev.hivens.tray.TrayStrings
import dev.hivens.ui.bootstrap.ShellStartup
import dev.hivens.ui.bootstrap.StartupPolicy
import dev.hivens.ui.chrome.LocalChromeClose
import dev.hivens.ui.chrome.LocalComposeWindow
import dev.hivens.ui.chrome.LocalWindowHide
import dev.hivens.ui.chrome.LocalWindowHost
import dev.hivens.ui.chrome.LocalWindowState
import dev.hivens.ui.chrome.ProvideDesktopWindowFrame
import dev.hivens.ui.chrome.WindowResizeHandles
import dev.hivens.ui.chrome.inputEventOf
import dev.hivens.ui.chrome.unclaimedPresses
import dev.hivens.ui.chrome.allows
import dev.hivens.ui.chrome.minimum
import dev.hivens.ui.chrome.size
import dev.hivens.ui.components.QuitGate
import dev.hivens.ui.components.QuitWithGameHost
import dev.hivens.ui.console.ConsoleCommands
import dev.hivens.ui.customization.CustomizationStore
import dev.hivens.ui.customization.LocalCustomization
import dev.hivens.ui.debug.DebugOverlay
import dev.hivens.ui.debug.DebugOverlayState
import dev.hivens.ui.debug.IdentitySlotChromeModifier
import dev.hivens.ui.debug.IdentityWidgetDecorator
import dev.hivens.ui.diag.RenderBackend
import dev.hivens.ui.diag.SkinemaGate
import dev.hivens.ui.diag.UiRecoverySignal
import dev.hivens.ui.diag.probe
import dev.hivens.ui.generated.resources.Res
import dev.hivens.ui.host.CompositionWindows
import dev.hivens.ui.host.DesktopWindowBackend
import dev.hivens.ui.host.HostedWindow
import dev.hivens.ui.host.KernelLocals
import dev.hivens.ui.host.MainWindowNavigation
import dev.hivens.ui.host.WindowCommand
import dev.hivens.ui.host.WindowId
import dev.hivens.ui.host.WindowOwner
import dev.hivens.ui.host.WindowRegistry
import dev.hivens.ui.i18n.nexiraStrings
import dev.hivens.ui.layers.LayerHost
import dev.hivens.ui.layers.rememberWindowLayers
import dev.hivens.ui.legacy.RetiredClientsGate
import dev.hivens.ui.logic.PostLaunchGate
import dev.hivens.ui.logic.PostLaunchMove
import dev.hivens.ui.navigation.LauncherConfigs
import dev.hivens.notices.api.Kind
import dev.hivens.ui.notifications.NotificationCenter
import dev.hivens.notices.api.Severity
import dev.hivens.ui.screens.MigrationScreen
import dev.hivens.pack.page.settings.PackSettingsCategory
import dev.hivens.ui.system.SystemNotifier
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.ThemeRevealHost
import dev.hivens.ui.theme.rememberThemeReveal
import dev.hivens.console.api.ConsoleKeys
import dev.hivens.ui.widgets.modules.WidgetModules
import dev.hivens.services.HostApi
import dev.hivens.widget.api.LocalSlotChromeModifier
import dev.hivens.widget.api.LocalWidgetDecorator
import dev.hivens.widget.api.WidgetRegistry
import dev.hivens.widget.api.WidgetScope
import dev.hivens.widget.api.WindowInputs
import dev.hivens.widget.model.Frame
import dev.hivens.window.OpeningFrame
import dev.hivens.window.WindowHost
import dev.hivens.window.WindowManagerProbe
import dev.hivens.window.WindowSessionRecorder
import dev.hivens.window.fillUnpainted
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.slf4j.LoggerFactory
import java.awt.Color as AwtColor
import javax.swing.SwingUtilities
import kotlin.system.exitProcess
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

// Windows Application User Model ID for toast routing (libnotify / SystemNotifier).
// Matches the macOS bundleID for a single cross-platform identity; ignored on
// Linux. Windows shows a toast only for an AUMID an installed shortcut carries:
// the installer's shortcuts carry this one (setup.iss), and the portable build,
// which has no shortcut, gets no toasts while Windows still reports them shown.
private const val NEXIRA_APP_ID = "dev.hivens.nexira"

// ─── App Shell ───────────────────────────────────────────────────────────────

/**
 * Compose-side shell content: tray bootstrap + raise-tick .show watcher +
 * migration / AppRoot branch. Runs INSIDE the window that [ShellHost] owns
 * -- the window is created BEFORE the services so the boot threshold can render, so
 * the window-level callbacks this used to install directly on Window() are
 * late-bound through [chrome] instead. Receives the pre-Compose
 * [LauncherBootstrap.Result] from the boot thread; everything below this
 * is pure Compose.
 *
 * Drawn inside [HostGraph] with [boot]'s own services, here rather than by the caller, so
 * no caller can draw the shell without the graph it injects from.
 */
@Composable
fun FrameWindowScope.AppShellContent(
    boot: LauncherBootstrap.Result,
    windowState: WindowState,
    visibleState: MutableState<Boolean>,
    chrome: WindowChromeHooks,
    opening: OpeningFrame,
    frame: Frame,
    ownFrame: Boolean,
    look: ShellLook,
    exitApp: () -> Unit,
) {
    HostGraph(boot.graph) {
        ShellContent(boot, windowState, visibleState, chrome, opening, frame, ownFrame, look, exitApp)
    }
}

@OptIn(ExperimentalResourceApi::class)
@Composable
private fun FrameWindowScope.ShellContent(
    boot: LauncherBootstrap.Result,
    windowState: WindowState,
    visibleState: MutableState<Boolean>,
    chrome: WindowChromeHooks,
    opening: OpeningFrame,
    frame: Frame,
    ownFrame: Boolean,
    look: ShellLook,
    exitApp: () -> Unit,
) {
    // Tray teardown is composition-scoped: the tray is re-init'd per
    // composition (see the tray LaunchedEffect below), so disposing it here
    // gives a clean shutdown -> init cycle across a shell restart. Process-
    // lifetime teardown (puppet server, the services) is deliberately NOT here: it
    // also fires when the composition is disposed on a crash, which would stop
    // the services out from under the recovery restart loop. It lives in a JVM
    // shutdown hook in Main instead.
    val tray: TrayController = hostService()

    DisposableEffect(Unit) {
        onDispose {
            tray.shutdown()
            SystemNotifier.shutdown()
        }
    }

    val settingsService: ISettingsService      = hostService()
    val controller: LauncherController         = hostService()
    val debugOverlay: DebugOverlayState        = hostService()
    val widgetRegistry: WidgetRegistry         = hostService()
    val widgetModules: WidgetModules           = hostService()
    val appLevel: WidgetScope = hostService()
    // The app level outlives this shell, and with it the record of which of its parts
    // could not be made. A shell made again after a crash reload gives them another
    // try before anything in it reads them.
    remember(appLevel) { appLevel.retryFailed() }
    val packRepository: IPackRepository = hostService()
    // Shared process-lifetime scope (createdAtStart in appModule; canceled
    // by AppCoroutineScopeHook on JVM shutdown). Same instance backs
    // LauncherController.appScope and any other fire-and-forget work.
    val applicationScope: CoroutineScope        = hostService()

    val settings = remember { settingsService.getSettings() }

    // The host's console commands, declared in ConsoleCommands, added to the console where the document brings it in,
    // for as long as this shell is up. The UI-debug toggle is among them only on a build that has the overlay (F9 stays
    // the primary way in). Asking for the console is also what starts it writing the launches, as the shell comes up and
    // before anything can be launched.
    val console = remember(appLevel) { appLevel.find(ConsoleKeys.Console)?.state?.value }
    DisposableEffect(console) {
        val overlayToggle: (() -> Unit)? = if (debugOverlay.available) debugOverlay::toggle else null
        val commands = console?.let { ConsoleCommands.addTo(
            console = it,
            debugOverlayToggle = overlayToggle,
            // Busy from the first prepare step, not from the moment a game
            // process exists: the download and the unpack run in this process.
            launcherIsBusy = {
                val state = controller.state.value
                state !is LaunchState.Idle && state !is LaunchState.Error
            },
            // Same self-relaunch the recovery restart uses: spawn the binary again
            // and let this process go. False means there is nothing to spawn (a
            // dev run), and then nothing happens at all.
            restartWorld = { if (AppRelauncher.relaunch()) exitProcess(0) else false },
        ) }
        onDispose { commands?.close() }
    }

    // The window's state and the one way to change it: maximised and minimised as
    // the system reports them, what the window manager allows, and the system's own
    // frame where there is one, which moves, resizes and snaps the window itself
    // (see WindowHost). Every piece of the custom frame asks it before it offers
    // itself, and nothing here keeps a view of the window of its own.
    val windowHost = remember {
        WindowHost.attach(
            window       = window,
            handle       = window.windowHandle,
            customFrame  = ownFrame,
            allows       = frame.allows,
            firstRestore = opening.normal,
            restoreSize  = frame.size,
        ).also { host -> frame.minimum?.let(host::keepMinimumSize) }
    }
    DisposableEffect(windowHost) { onDispose { windowHost.close() } }
    val windowRegistry: WindowRegistry = hostService()
    val windows: CompositionWindows = hostService()
    val windowStatus by windowHost.status.collectAsState()

    // Remembers how the window is left, for the next start to open it that way.
    // Only where the window manager lets the window place itself: elsewhere the
    // next start ignores the record anyway (see openingFrame).
    if (WindowManagerProbe.allowsCustomFrame) {
        DisposableEffect(windowHost) {
            val recorder = WindowSessionRecorder.start(windowHost, boot.paths.dataDir, opening.normal)
            onDispose { recorder.close() }
        }
    }

    // Skinema media (FFmpeg natives) can be disabled by boot recovery on an
    // environment where it fails; latch the process gate before the background
    // or any player composes.
    remember { SkinemaGate.enabled = ModuleId.Skinema.id !in settings.disabledModules }

    // Which backend Skiko settled on. Resolved after the first frame, because
    // the layer picks its API while it initialises, and recorded once: a shell
    // that fell back to software rasterises the whole window on the CPU, which
    // is felt across the machine and is otherwise indistinguishable in a report
    // from a launcher that is simply busy.
    LaunchedEffect(window) {
        withFrameNanos { }
        LoggerFactory.getLogger("RenderBackend").info("UI render backend: {}", RenderBackend.probe(window))
    }

    // Window starts visible. Tray is the dock-style fallback for
    // close-while-game-running, not a launcher hide-by-default
    // mode -- a start-in-tray toggle was tried and dropped; it
    // confused users (launcher invisible after first run) without
    // a clear use case. The state itself lives in ShellHost (it is a
    // Window() parameter there); the delegate keeps every reader/writer.
    var isWindowVisible by visibleState

    // Bringing the window back is two writes, not one: setting visible=true
    // alone leaves a window that was taskbar-minimized before it was hidden
    // minimized, so the tray click that asked for it reads as doing nothing.
    val revealWindow: () -> Unit = {
        windowHost.unminimize()
        isWindowVisible = true
    }

    // Bumped each time the window has to come to the front: the .show signal of a
    // second launch, and the quit question below. The Window content uses it to
    // invoke window.toFront() / requestFocus(), so the window is raised and not
    // just made visible behind other windows.
    var raiseTick by remember { mutableStateOf(0) }

    // Every way out of the launcher goes through here. With a game running it asks
    // first (see QuitWithGameHost), otherwise it quits as it always has. The question
    // is drawn in this window, which is hidden to the tray while a game runs, so the
    // window comes back and to the front first: asked in a hidden window, tray Exit
    // did nothing anyone could see.
    val quitGate = remember { QuitGate() }
    val quit: () -> Unit = {
        val state = controller.state.value
        if (controller.runningPackInstanceId.value != null || state is LaunchState.GameRunning || state is LaunchState.Stopping) {
            revealWindow()
            raiseTick++
            quitGate.request()
        } else {
            exitApp()
        }
    }

    // How the launcher looks and speaks is the modules'. The shell draws in the look the manager
    // answers and with the words the language module answers at the app level, and with its
    // fallbacks where the document brings no such module (see ShellLookValues). What decides the
    // look, the system's colour scheme among it, the modules read themselves.
    val words = appLevel.read(ShellLookValues.Words)

    // Collapsed to the changes this shell acts on. Preparing and downloading emit
    // per chunk and per verified file, and the shell reads neither the stage nor the
    // progress, so a thousand-file install recomposed the root a few thousand times
    // and re-ran everything keyed on it.
    val launchState by remember(controller) {
        controller.state.distinctUntilChanged { old, new -> old.isPreparing() && new.isPreparing() }
    }.collectAsState(initial = controller.state.value)

    LaunchedEffect(Unit) {
        val showFile = boot.paths.dataDir.resolve(".show").toFile()
        while (true) {
            delay(500.milliseconds)
            // The check and the delete off the UI thread: twice a second for the
            // life of the process, and a stall per tick on a data directory that is
            // network-mounted or asleep.
            val signalled = withContext(Dispatchers.IO) { showFile.exists().also { if (it) showFile.delete() } }
            if (signalled) {
                revealWindow()
                raiseTick++
            }
        }
    }

    // Getting out of the way once the game is up is the shell's move, not a
    // screen's: the classic dashboard widget that used to own it is composed for
    // one launch path, so a pack started from the Library or a pack page -- or a
    // relaunch driven from a notification -- left the launcher sitting in front
    // of the game.
    val postLaunch = remember {
        PostLaunchGate(runningAtMount = (controller.state.value as? LaunchState.GameRunning)?.handle)
    }

    // What the tray tooltip and the quit question name: the pack whose game the controller runs.
    val runningPackId by controller.runningPackInstanceId.collectAsState()
    val installedPacks by packRepository.observe().collectAsState()
    val runningName = runningPackId?.let { id -> installedPacks.firstOrNull { it.id == id }?.displayName }

    LaunchedEffect(launchState, runningName) {
        when (launchState) {
            is LaunchState.GameRunning, is LaunchState.Stopping -> tray.setGameStatus(true, runningName)
            is LaunchState.Error -> {
                tray.setGameStatus(false)
                if (!isWindowVisible) {
                    SwingUtilities.invokeLater { isWindowVisible = true }
                }
            }
            else -> tray.setGameStatus(false)
        }
        val move = postLaunch.onState(
            state = launchState,
            // Read where it is acted on: Downloading re-keys this effect on every
            // progress tick, and getSettings takes the lock a save holds across a
            // file write.
            hideAfterStart = launchState is LaunchState.GameRunning &&
                settingsService.getSettings().closeAfterStart,
            // isSupported, not canBeReady: hiding into a tray that is still
            // settling -- or never comes up at all -- leaves nothing to click.
            // The close button prefers canBeReady because its alternative is
            // quitting the launcher; here the alternative is the taskbar.
            trayReady       = tray.isSupported,
            windowMinimized = windowStatus.minimized,
        )
        // Recorded, because the decision is otherwise invisible: "the launcher did
        // not hide" and "it hid into a tray that is not there" and "it asked the
        // compositor to minimize and was ignored" look identical from the outside,
        // and the action log is what a diagnostic bundle carries.
        when (move) {
            PostLaunchMove.Stay       -> Unit
            PostLaunchMove.HideToTray -> {
                ActionRing.record("Game started: hiding the launcher to the tray")
                // Also to the log file: the action ring lives in memory and reaches a
                // reader only through a diagnostic bundle, which is a lot to collect
                // for one line while chasing "it did not hide".
                LoggerFactory.getLogger("PostLaunch").info("Game running: hiding the launcher to the tray")
                SwingUtilities.invokeLater { isWindowVisible = false }
            }
            PostLaunchMove.Minimize   -> {
                ActionRing.record("Game started: no tray icon is up, minimizing the window instead")
                LoggerFactory.getLogger("PostLaunch").info("Game running: no tray icon, minimizing the window")
                windowHost.minimize()
            }
            PostLaunchMove.Restore    -> windowHost.unminimize()
        }
    }

    CompositionLocalProvider(LocalTranslator provides words) {
        val s = nexiraStrings()

        // A sample of the interface's own words, which the bridge asks the look about:
        // a locale whose script the interface face cannot cover is drawn in the face the
        // look has for that script. Asked of the locale's own strings rather than of a
        // list of language tags, so the next locale that needs this is picked up without
        // touching a list here. A handful of structural labels is enough: if the
        // interface is in that language at all, they are in it too.
        val interfaceText = s.text("settingsTitle") + s.text("navLibrary") + s.text("aboutTitle")

        // Came back from a crash restart: surface a one-shot notice so the reload,
        // which steps back from the page that was shown, is not silent.
        // consumeRecovered() is one-shot, so a normal start stays quiet.
        // Composing is not evidence of anything: the shell mounts under the
        // still-opaque threshold, and a render-path crash happens after this
        // point by construction. Staying up is the evidence, so the crash guard
        // hears about it only once the session has lasted.
        //
        // An older launcher that replaced itself with this one as a whole file waits
        // on the same evidence. A build that has stayed up this long is kept, and its
        // predecessor's backup goes; one that dies before it is put back. In this
        // composition's own effect, so a crash reload in between cancels it.
        val dataDir: Path = hostService()
        LaunchedEffect(Unit) {
            delay(UiRecoverySignal.HEALTHY_SESSION_MS.milliseconds)
            UiRecoverySignal.noteShellHealthy()
            withContext(Dispatchers.IO) { WholeFileUpdateLeftovers.tidy(dataDir) }
        }

        val notificationCenter: NotificationCenter = hostService()
        LaunchedEffect(Unit) {
            if (UiRecoverySignal.consumeRecovered()) {
                notificationCenter.push(
                    sourceKey = "ui-recovery",
                    sender    = Branding.TITLE,
                    iconUrl   = null,
                    severity  = Severity.Warn,
                    kind      = Kind.OneShot,
                    title     = s.text("recoveryReloadedNotice"),
                )
            }
        }

        // A store written by a newer build opens read-only, which is right -- this
        // build cannot represent everything in it and must not write it back. The
        // session goes on accepting edits regardless, so say once that they will
        // not survive it. Sticky, not one-shot: a notice about work being lost
        // must not age out before the work is done. Keyed, so a shell reload after
        // a crash updates the same entry instead of stacking another.
        LaunchedEffect(Unit) {
            // The launcher's own stores by its own words for them, and a module's by the word
            // the module gave for it, in the module's words.
            val affected = NewerBuildData.affectedWithReason().map { (store, reason) ->
                reason to when (store) {
                    ReadOnlyStore.PackLibrary -> s.text("readOnlyDataLibrary")
                    ReadOnlyStore.Layout      -> s.text("readOnlyDataLayout")
                    ReadOnlyStore.Accounts    -> s.text("readOnlyDataAccounts")
                    ReadOnlyStore.Settings    -> s.text("readOnlyDataSettings")
                }
            } + NewerBuildData.modulesWithReason().map { (store, reason) -> reason to words.strings(store.module).text(store.name) }
            if (affected.isEmpty()) return@LaunchedEffect
            // One notice per reason, because the two say opposite things about
            // what to do: a newer file is fixed by updating, and an older one is
            // fixed by going back. A single sentence covering both would be wrong
            // for whichever half the reader has.
            affected.groupBy({ it.first }, { it.second }).forEach { (reason, names) ->
                val named = names.joinToString(", ")
                notificationCenter.push(
                    sourceKey = "storage-read-only-${reason.name.lowercase()}",
                    sender    = Branding.TITLE,
                    iconUrl   = null,
                    severity  = Severity.Warn,
                    kind      = Kind.Sticky,
                    title     = s.text("readOnlyDataTitle"),
                    body      = when (reason) {
                        ReadOnlyReason.NewerBuild       -> s.text("readOnlyDataBody", named)
                        ReadOnlyReason.UnreadableFormat -> s.text("readOnlyDataBodyOldFormat", named)
                        ReadOnlyReason.Damaged          -> s.text("readOnlyDataBodyDamaged", named)
                    },
                )
            }
        }

        // A widget module crashed the interface and the recovery switched it off.
        // Said once the shell is back, because the person has to know why the
        // widgets went and where to switch the module back on.
        val crashNotice by widgetModules.crashNotice.collectAsState()
        LaunchedEffect(crashNotice) {
            val notice = crashNotice ?: return@LaunchedEffect
            notificationCenter.push(
                sourceKey = "widget-module-crash",
                sender    = Branding.TITLE,
                iconUrl   = null,
                severity  = Severity.Warn,
                kind      = Kind.Sticky,
                title     = s.text("moduleCrashedTitle", notice.name),
                body      = s.text("moduleCrashedBody", notice.failure),
            )
            widgetModules.consumeCrashNotice()
        }

        // What the retired SmartyCraft server path left under clients/. Announced
        // once per session and only while it is there: the files are the player's,
        // so the launcher says what it found and offers to help, and touches
        // nothing until asked. The check lists one directory and stops at the first
        // entry -- measuring gigabytes is the surface's job, when it is opened.
        val retiredClients: RetiredClientScanner = hostService()
        val retiredGate: RetiredClientsGate = hostService()
        LaunchedEffect(Unit) {
            val count = withContext(Dispatchers.IO) {
                if (retiredClients.anyLeftBehind()) retiredClients.count() else 0
            }
            if (count == 0) return@LaunchedEffect
            notificationCenter.push(
                sourceKey = "retired-clients",
                sender    = Branding.TITLE,
                iconUrl   = null,
                severity  = Severity.Info,
                kind      = Kind.Sticky,
                title     = s.text("retiredTitle"),
                body      = s.text("retiredNoticeBody", count),
                actions   = listOf(
                    NotifAction(
                        id = "retired-clients-open",
                        label = s.text("retiredNoticeAction"),
                        onClick = { retiredGate.show() },
                    ),
                ),
            )
        }
        // What a build before the rail's own selection left in the customization file,
        // provided as [LocalCustomization]: the left rail's defaults of its selection.
        val customizations: CustomizationStore = hostService()
        val customization = customizations.settings

        // Localized tray labels, derived from the active locale's strings.
        // Strings is a data class, so its structural equality lets the
        // locale-reactive effect below re-fire only when a label actually
        // changes -- not on every unrelated recomposition.
        val trayLabels = TrayStrings(
            statusIdle    = s.text("trayStatusIdle"),
            statusRunning = s.text("trayStatusRunning"),
            show          = s.text("trayShow"),
            console       = s.text("trayConsole"),
            exit          = s.text("trayExit"),
        )

        // ── Bring-up: tray and notifier (run once) ──
        // The sequence itself lives in ShellStartup, outside composition and
        // over functions rather than the singletons, so its order -- which is
        // load-bearing -- can be verified. This site only wires the real ones in.
        LaunchedEffect(Unit) {
            ShellStartup(
                policy = StartupPolicy(
                    trayEnabled         = ModuleId.Tray.id   !in settings.disabledModules,
                    notifierEnabled     = ModuleId.Notify.id !in settings.disabledModules,
                ),
                bringUpTray     = { icon ->
                    withContext(Dispatchers.IO) {
                        tray.init(iconStream = icon.inputStream(), strings = trayLabels, appName = Branding.TITLE)
                    }
                },
                bringUpNotifier = { icon ->
                    withContext(Dispatchers.IO) {
                        SystemNotifier.init(appName = Branding.TITLE, appId = NEXIRA_APP_ID, iconBytes = icon)
                    }
                },
                // Off the composition dispatcher: Res.readBytes is suspend but never
                // dispatches, so reading it here would inflate a jar entry on the EDT.
                readIcon        = { path -> withContext(Dispatchers.IO) { Res.readBytes(path) } },
                trayIsSupported = { tray.isSupported },
                showWindow      = revealWindow,
            ).run(windowVisible = { isWindowVisible })
        }

        // ── Tray / notifier callbacks (run once) ──────────────────────
        // Every captured reference is a stable singleton or remembered state,
        // so a Unit key is correct -- the assignments need to happen exactly
        // once, not on every recomposition.
        LaunchedEffect(Unit) {
            tray.onShowWindow = {
                SwingUtilities.invokeLater { revealWindow() }
            }

            // libnotify fires on its own thread, so hop to the AWT thread
            // before touching window state.
            SystemNotifier.onShowWindow = {
                SwingUtilities.invokeLater { revealWindow() }
            }

            tray.onExit = {
                SwingUtilities.invokeLater { quit() }
            }

            tray.onShowConsole = {
                SwingUtilities.invokeLater { windows.show(LauncherConfigs.ConsoleComposition) }
            }
        }

        // ── Locale-reactive tray labels ───────────────────────────────
        // init() captures the first locale's labels and no-ops afterwards;
        // this republishes them when the user switches language at runtime so
        // the tray menu + tooltip don't stay stuck in the startup locale.
        LaunchedEffect(trayLabels) {
            tray.updateStrings(trayLabels)
        }

        // First-time-only OS notification when the window hides to the tray:
        // a desktop banner (visible while the window is gone) so the user
        // knows the launcher is still running, not closed. isWindowVisible
        // only ever goes false via a tray-hide path, so the visible -> hidden
        // transition is the trigger; it fires once ever, then persists the
        // suppression flag. Posting + the disk save run off the UI thread.
        LaunchedEffect(isWindowVisible) {
            if (isWindowVisible || !SystemNotifier.isSupported) return@LaunchedEffect
            if (settingsService.getSettings().trayHintShown) return@LaunchedEffect
            val posted = withContext(Dispatchers.IO) {
                SystemNotifier.notifyTrayHint(
                    title     = s.text("trayHintTitle"),
                    body      = s.text("trayHintBody"),
                    showLabel = s.text("trayHintShow"),
                )
            }
            if (posted) withContext(Dispatchers.IO) {
                settingsService.updateSettings { it.copy(trayHintShown = true) }
            }
        }

        // The console is a window of its own beside this one (see ShellHost) and
        // draws in what this shell decided, published for it here.
        PublishShellLook(look, appLevel, interfaceText, customization)

        // ── Main window ────────────────────────────────────────────────
        // The close path: hide to the tray if it is available, else quit. Hoisted so
        // the OS close request and the custom caption Close button (LocalChromeClose)
        // share it.
        val onCloseChrome: () -> Unit = {
            if (tray.canBeReady) {
                // canBeReady (not isSupported) so we don't kill the launcher
                // mid-init while the tray library is still settling D-Bus /
                // SNI handshake. If it ultimately fails, the user can quit via
                // tray (when it appears) or kill the process -- strictly
                // better than exiting on a close request the user clearly
                // meant as "minimize".
                isWindowVisible = false
            } else {
                quit()
            }
        }
        // Window-level callbacks, late-bound: the window itself is created
        // before the services in ShellHost, so the real handlers register here once the
        // shell mounts. Plain assignments -- the window reads the hooks at
        // event time, and recomposition keeps them pointing at fresh captures.
        chrome.onCloseRequest = onCloseChrome
        // The main window as the host has it: what its WindowHost reads cut down to what
        // its config allows, every window command, its own close path, and a raise that
        // also brings it back from the tray, the same two steps a second launch takes.
        val closeMain by rememberUpdatedState(onCloseChrome)
        // What the person does in the window that nothing focused took, for whatever in the document takes it.
        val mainInput = remember { WindowInputs() }
        val backendScope = rememberCoroutineScope()
        val mainBackend = remember(windowHost) {
            DesktopWindowBackend(
                host     = MutableStateFlow(windowHost),
                scope    = backendScope,
                commands = WindowCommand.entries.toSet(),
                frame    = frame,
                ownFrame = ownFrame,
                onClose  = { closeMain() },
                onRaise  = {
                    revealWindow()
                    raiseTick++
                },
                input    = mainInput,
            )
        }
        // The window's layers and its dismiss stack, mounted at the root of the
        // window's level below. Escape that nothing focused used becomes back, which
        // a Compose popup or dialog opened later takes before the stack does. The
        // preview hook only keeps a held Escape from closing one thing per repeat. A
        // key nothing focused took and the stack did not close anything with is the
        // window's input: what it means is the document's, through whatever takes it,
        // so a focused field keeps its own keys.
        val windowLayers = rememberWindowLayers()
        chrome.onPreviewKey = { ev ->
            windowLayers.dismiss.onPreviewKeyEvent(ev)
            false
        }
        chrome.onKey = { ev ->
            windowLayers.dismiss.onKeyEvent(ev) || inputEventOf(ev, windowLayers.modalOpen)?.let(mainInput::deliver) == true
        }
        run {
            // Pulled-forward: triggered by the .show watcher above when a
            // second instance fires its signal. Skip on raiseTick == 0 so
            // the first composition doesn't steal focus from whatever the
            // user was doing when the launcher started.
            LaunchedEffect(raiseTick) {
                if (raiseTick == 0) return@LaunchedEffect
                SwingUtilities.invokeLater { windowHost.raise() }
            }

            KernelLocals {
            CompositionLocalProvider(
                LocalCustomization                       provides customization,
                // Dev UI-debug seams: report-only bounds instrumentation, mounted
                // ONLY while a non-release build has the overlay on AND a facet needs
                // it -- else identity, so a dev build with the overlay off runs the
                // exact release tree (and the perf HUD then measures a clean UI).
                // An arrangement published while somebody arranges stands in for them.
                LocalWidgetDecorator                     provides
                    if (debugOverlay.available && debugOverlay.enabled && debugOverlay.needsDecorators)
                        debugOverlay.widgetDecorator else IdentityWidgetDecorator,
                LocalSlotChromeModifier                  provides
                    if (debugOverlay.available && debugOverlay.enabled && debugOverlay.needsDecorators)
                        debugOverlay.slotChrome else IdentitySlotChromeModifier,
                LocalWindowState                         provides windowState,
                LocalWindowHost                          provides windowHost,
                LocalComposeWindow                       provides window,
                LocalChromeClose                         provides onCloseChrome,
                LocalWindowHide                          provides { isWindowVisible = false },
            ) {
            // Every axis of the look the manager answers, around all the window draws.
            // The shell knows none of them: it wraps what it draws in the one value.
            appLevel.read(ShellLookValues.Look).Provide {

            // The main window in the host's registry, and its level, for as long as
            // this shell draws it. The console is a window of its own beside it.
            HostedWindow(WindowId.Main, WindowOwner.Launcher, mainBackend, windowRegistry) {
            // The caption buttons and the drag lane offer what the window allows, read off
            // the window's level, so they stand inside it.
            ProvideDesktopWindowFrame(window, windowHost, onCloseChrome) {
            // A notification action opens here, in the main window, and raises it.
            MainWindowNavigation(raise = mainBackend::raise)
            // The pointer's thumb buttons, told to the window's input.
            ThumbButtons(window, windowLayers, mainInput)
            // A press nothing under the pointer took is the window's input too.
            LayerHost(windowLayers, Modifier.fillMaxSize().unclaimedPresses(mainInput) { windowLayers.modalOpen }) {
            val themeReveal = rememberThemeReveal()
            // The bridge from the look the manager answers above to Compose and Material.
            ProvideInterfaceText(interfaceText) {
                // What shows where Skia has not drawn yet while the window grows:
                // the page colour, so a resize shows the theme and not light grey.
                val page = NxColor.page
                SideEffect { window.fillUnpainted(AwtColor(page.toArgb(), false)) }
                ThemeRevealHost(themeReveal) {
                val migration = boot.pendingMigration
                if (migration != null) {
                    // Migration is mandatory: the screen does not return
                    // to AppRoot on completion. The user clicks Quit and
                    // relaunches; the next process sees the .migrated
                    // marker and skips this branch. Local capture so
                    // the smart cast survives the nested MigrationScreen
                    // call -- boot.pendingMigration is a public property
                    // declared in client-launcher, and Kotlin's smart-cast
                    // doesn't extend across module boundaries.
                    MigrationScreen(
                        source = migration,
                        target = boot.paths.dataDir,
                        onQuit = exitApp,
                    )
                } else {
                    AppRoot()
                }
                } // end ThemeRevealHost
            }
            // Dev UI-debug overlay: top of the shell Box z-order (above AppRoot and
            // NotificationStack).
            // Inert unless a non-release build has the master toggle on.
            ProvideInterfaceText(interfaceText) {
                DebugOverlay(debugOverlay)
                // Inside the theme on purpose: the question is a dialog on the window's
                // layers, which takes its composition locals from where it is opened,
                // and one opened outside the theme finds none and takes the shell down.
                // The question a quit asks when a game is running. Both answers record
                // the session before the process goes; stopping waits for the game's
                // own shutdown, bounded so a game that will not go cannot hold the
                // launcher open.
                QuitWithGameHost(
                    gate = quitGate,
                    packName = runningName,
                    onLeaveRunning = {
                        applicationScope.launch {
                            controller.settleSessionForQuit()
                            SwingUtilities.invokeLater { exitApp() }
                        }
                    },
                    onStopGame = {
                        applicationScope.launch {
                            controller.abort()
                            withTimeoutOrNull(QUIT_STOP_WAIT) {
                                controller.state.first { it is LaunchState.Idle || it is LaunchState.Error }
                            }
                            SwingUtilities.invokeLater { exitApp() }
                        }
                    },
                )
            }
            // Synthetic resize grips, since undecorated drops the native border. They
            // gate themselves on what the window publishes: its own frame (else the
            // OS frame resizes), Floating, a resize the window allows, and no native
            // frame that resizes it already. Transparent, so otherwise harmless.
            WindowResizeHandles(window = window, host = windowHost)
            } // end LayerHost
            } // end ProvideDesktopWindowFrame
            } // end HostedWindow(Main)
            } // end Look.Provide
            } // end CompositionLocalProvider(LocalCustomization)
            } // end KernelLocals
        }
    }
}

/** Getting a launch ready: the two states that change with every chunk and every file. */
private fun LaunchState.isPreparing(): Boolean = this is LaunchState.Prepare || this is LaunchState.Downloading

/**
 * How long quitting waits for a game it was asked to stop. The game gets its own
 * termination grace and then a forced kill; this only has to outlast both.
 */
private val QUIT_STOP_WAIT = 15.seconds
