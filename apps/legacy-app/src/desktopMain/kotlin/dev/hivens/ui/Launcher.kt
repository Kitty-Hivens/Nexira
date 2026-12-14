package dev.hivens.ui

import dev.hivens.app.windows.AppWindow
import dev.hivens.app.windows.AppWindows
import dev.hivens.platform.api.Platform
import dev.hivens.platform.api.PlatformEvent
import dev.hivens.platform.api.PlatformSubscription
import dev.hivens.app.information.api.AppInformation
import dev.hivens.clipboard.api.Clipboard
import dev.hivens.cursor.api.Cursors
import dev.hivens.textinput.api.TextInput
import dev.hivens.window.api.Windows
import kotlin.coroutines.EmptyCoroutineContext
import java.util.concurrent.TimeUnit
import java.util.concurrent.CompletableFuture
import dev.hivens.draw.api.DrawTargets
import dev.hivens.draw.gl.GlDrawTargets
import dev.hivens.draw.software.SdlSurfaceDrawTargets
import dev.hivens.filedialog.api.FileDialogs
import dev.hivens.toolkit.compose.ComposeToolkit
import dev.hivens.toolkit.compose.ComposeUi
import dev.hivens.ui.host.ownFrameAllowedBy
import dev.hivens.ui.i18n.NexiraStrings
import dev.hivens.widget.model.Frame
import dev.hivens.window.FrameRegions
import dev.hivens.window.OpeningFrame
import dev.hivens.window.api.Window
import dev.hivens.window.api.WindowSurface
import dev.hivens.window.useFrameRegions
import dev.hivens.core.activity.ActivityRegistry
import dev.hivens.core.api.interfaces.IPackRepository
import dev.hivens.core.api.interfaces.ISettingsService
import dev.hivens.core.io.IconProcessor
import dev.hivens.core.update.PackUpdateStatusHub
import dev.hivens.launcher.CrashReporter
import dev.hivens.launcher.PackInstallService
import dev.hivens.launcher.instance.InstanceContentUpdater
import dev.hivens.launcher.legacy.RetiredDataSweeper
import dev.hivens.launcher.platform.PlatformPaths
import dev.hivens.tray.LibTrayController
import dev.hivens.tray.TrayController
import dev.hivens.ui.activity.ActivityCommands
import dev.hivens.ui.activity.ActivityDriver
import dev.hivens.ui.activity.SelectionRegistry
import dev.hivens.ui.audio.AudioPlayer
import dev.hivens.ui.audio.MediaSessionBridge
import dev.hivens.ui.audio.PlaybackRouter
import dev.hivens.ui.audio.SkinemaEngines
import dev.hivens.ui.audio.WallpaperSession
import dev.hivens.ui.audio.decodeArtwork
import dev.hivens.ui.background.BackgroundManager
import dev.hivens.ui.background.BackgroundOptimizer
import dev.hivens.ui.background.DesktopWallpaperIntake
import dev.hivens.background.api.WallpaperIntake
import dev.hivens.ui.bootstrap.GuiBootstrap
import dev.hivens.ui.bootstrap.RecoveryEntry
import dev.hivens.ui.debug.DebugOverlayState
import dev.hivens.ui.diag.CrashNotice
import dev.hivens.ui.diag.RenderBackend
import dev.hivens.ui.diag.ShellRecovery
import dev.hivens.ui.diag.StallProbe
import dev.hivens.ui.host.previews.PreviewLoop
import dev.hivens.ui.host.previews.PreviewDiagnostics
import dev.hivens.ui.diag.UiRecoverySignal
import dev.hivens.ui.host.CompositionWindows
import dev.hivens.ui.host.screensSeen
import dev.hivens.ui.host.InterfaceRestartLog
import dev.hivens.wardrobe.page.skins.DefaultSkinProvider
import dev.hivens.ui.legacy.RetiredClientsGate
import dev.hivens.ui.navigation.NavRequests
import dev.hivens.ui.notifications.IndicationCenter
import dev.hivens.ui.notifications.NotificationArchiveStore
import dev.hivens.ui.notifications.NotificationCenter
import dev.hivens.ui.notifications.drivers.InstallDriver
import dev.hivens.ui.notifications.drivers.LaunchDriver
import dev.hivens.ui.notifications.drivers.PackUpdateDriver
import dev.hivens.ui.platform.DesktopHostActions
import dev.hivens.system.api.HostActions
import dev.hivens.ui.platform.ImageIoIconProcessor
import dev.hivens.ui.puppet.PuppetServerLoader
import dev.hivens.ui.threshold.BootOutcome
import dev.hivens.ui.threshold.BootStage
import dev.hivens.ui.threshold.toStage
import dev.hivens.ui.utils.ConsoleSettingsStore
import dev.hivens.ui.utils.PreferenceWriter
import dev.hivens.ui.widgets.Sources
import dev.hivens.ui.widgets.modules.DesktopWidgetModuleHost
import dev.hivens.ui.widgets.modules.WidgetModules
import dev.hivens.ui.widgets.modules.offeredApis
import dev.hivens.ui.widgets.modules.offeredContributionKinds
import dev.hivens.ui.widgets.services.MusicPlayerService
import dev.hivens.ui.widgets.services.MusicPlayerServiceImpl
import dev.hivens.ui.widgets.state.WidgetStateFlushHook
import dev.hivens.ui.widgets.state.WidgetStateStore
import dev.hivens.update.DesktopIntegration
import dev.hivens.update.SetHandOff
import dev.hivens.update.module.UpdateHost
import dev.hivens.update.api.UpdateKeys
import dev.hivens.ui.update.StartupUpdate
import dev.hivens.scope.LevelScope
import kotlinx.coroutines.runBlocking
import dev.hivens.ui.update.LauncherUpdateHost
import dev.hivens.core.update.release.ReleasePlatform
import dev.hivens.launcher.di.DirectChannel
import dev.hivens.launcher.platform.AppRelauncher
import dev.hivens.scope.CommandRegistry
import dev.hivens.scope.SourceRegistry
import dev.hivens.widget.api.WidgetRegistry
import dev.hivens.widget.api.WidgetServiceRegistry
import dev.hivens.scope.command
import dev.hivens.scope.flowSource
import dev.hivens.widget.generated.GeneratedWidgetRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.ExperimentalResourceApi
import dev.hivens.launcher.di.LauncherGraph
import dev.hivens.services.Declarations
import dev.hivens.services.Maker
import org.slf4j.LoggerFactory
import java.nio.file.Path
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import kotlin.system.exitProcess
import kotlin.time.Duration.Companion.seconds

// ─── DI ──────────────────────────────────────────────────────────────────────

/**
 * The interface's services on the desktop, declared into [graph] beside the engine's through
 * [GuiBootstrap.completeBoot], without inverting the module dependency direction
 * (client-launcher must not know about app types).
 */
fun Declarations.ui(
    graph: LauncherGraph,
    platform: Platform,
    app: AppWindows<ComposeUi>,
    surface: WindowSurface,
    clipboard: Clipboard?,
) {
    // The windowing system and the application made of its windows, made before the boot because the window goes up
    // first and the boot runs behind it. Declared rather than reached for: everything that touches a window needs the
    // one thread the system insists on, and everything that opens one needs the application that owns the loop.
    single { platform }
    single { app }
    // What kind of graphics surface every window of this application is made with, settled once above. A window
    // opened for one way of drawing cannot be drawn on the other way, so every window has to agree.
    single { surface }
    // The dialogs the windowing system draws. They belong to the same system the windows do, which is why they can
    // finally be asked at all: the answer comes back through the pump, and the old shell had none. Declared only
    // where the assembly brought a provider, so a build without one has no file picker rather than a broken one.
    FileDialogs.found?.let { dialogs -> single<FileDialogs> { dialogs } }
    // The one made with the windowing system, so what a widget copies to and what the fields copy to are one thing.
    clipboard?.let { held -> single<Clipboard> { held } }
    uiCore(
            graph = graph,
            builtIn = GeneratedWidgetRegistry,
            moduleHost = { directory, dataDir ->
                DesktopWidgetModuleHost(
                    directory         = directory,
                    shadowDir         = dataDir.resolve("cache").resolve("widget-modules"),
                    offered           = offeredApis(),
                    contributionKinds = offeredContributionKinds(),
                )
            },
            platformSources = ::registerDesktopSources,
    )
    // What the desktop's media and the retired clients' reminder are made from, their composition roots, which they
    // read through the desktop's keys.
    single {
        val host: Maker = this
        MediaParts { type -> host.get(type) }
    }
    // What the launcher's own update is handed: a restart goes through the installed launcher, which runs the newest set.
    single<UpdateHost> {
        LauncherUpdateHost(
            dataDir = get<Path>(),
            transfers = get(),
            http = get<DirectChannel>().provider,
            platform = ReleasePlatform.current(),
            restartWith = { if (AppRelauncher.relaunch()) exitProcess(0) },
        )
    }
    single {
        val host: Maker = this
        RetiredParts { type -> host.get(type) }
    }

    // AWT-backed icon downscaler for the content scanner (the engine module
    // stays free of java.desktop; the seam interface lives in core).
    single<IconProcessor> { ImageIoIconProcessor() }
    // System tray (client-tray seam): one libtray-backed impl. A plain single, so
    // libtray's natives load only when something injects the tray.
    single<TrayController> { LibTrayController() }
    // The leftover-clients chore. The gate is what the reminder's action opens;
    // the sweeper is registered here rather than beside the scanner because its
    // one hook belongs to a app type: the default skins are read out of a
    // client jar, and on an upgraded install the retired tree is the only place
    // one lives until a pack is installed. Listing them extracts and caches the
    // PNGs for good -- nine off a modern client, the Steve and Alex pair off a
    // 1.12.2 one -- so the sweep does it once before the first deletion.
    // Otherwise somebody who cleared the folders first would find the wardrobe's
    // defaults gone for a reason they could not act on.
    single { RetiredClientsGate() }
    single {
        // Made here and declared nowhere, which matters: the class belongs to the wardrobe module, and that module
        // declares it too. Two declarations of one service collide, and the module that loses the race brings NO
        // keys at all, so the wardrobe went silent and the profile page fell over asking for a skin manager that
        // came with them. The host still names a module's class to warm its cache, which is the thing to undo
        // properly, and this at least stops it taking the module down.
        val paths: PlatformPaths = get()
        val skins = DefaultSkinProvider(
            librariesDir = paths.librariesDir,
            cacheDir = paths.skinCacheDir.resolve("defaults"),
            legacyClientsDir = paths.clientsDir,
        )
        RetiredDataSweeper(
            dataDir = get<Path>(),
            beforeFirstDelete = { withContext(Dispatchers.IO) { skins.list() } },
        )
    }
    // Audio engine for the player widgets. Survives recomposition; playback state
    // lives in the singleton so swapping the widget out of the layout does not stop
    // playback. Loudness is seeded from and written back to the settings file, the
    // same way the notification mute is: it is a property of the listener, and it
    // used to be reset to full on every launch.
    single {
        val settings: ISettingsService = get()
        val saved = settings.getSettings()
        AudioPlayer(
            scope         = get(),
            initialVolume = saved.audioVolume,
            persistVolume = { level ->
                settings.updateSettings { it.copy(audioVolume = level) }
            },
            initialQueue  = saved.audioQueue.mapNotNull { runCatching { Path.of(it) }.getOrNull() },
            initialIndex  = saved.audioQueueIndex,
            // Optional, and read as optional. The doc on this parameter says losing
            // the named output must never cost the sound itself, and a get() that
            // throws is exactly that cost, paid by everything else in the process
            // as well.
            engines       = SkinemaEngines(),
            artworkDecoder = { decodeArtwork(it) },
            persistQueue  = { files, index ->
                settings.updateSettings { it.copy(
                        audioQueue      = files.map { it.toString() },
                        audioQueueIndex = index,
                    ) }
            },
        )
    }

    // What a widget asks about playback, and the one place the answer comes from.
    //
    // It used to be provided by every player widget into the widget service
    // registry and read by one consumer, which had a fallback to this same engine
    // for when none was mounted. Every path already ended at one object, so the
    // round trip decided which wrapper was asked and nothing else: ten
    // registrations, one reader, and a churn the drag ghost could steal from,
    // since a ghost and its source share an instance id and the ghost's dispose
    // unregistered what the source had provided.
    //
    // App-static instead, like the data sources and the commands beside it. The
    // widgets read the contract rather than the engine, which is what lets the
    // thing behind it change without any of them knowing.
    single { WallpaperSession(get()) }
    single { PlaybackRouter(get(), MusicPlayerServiceImpl(get()), get<WallpaperSession>()) }
    // Bound to the same instance rather than built twice: the background asks for
    // the router by its own type to say who owns the session, and everything else
    // asks for the contract. Two instances would mean the switch and the readers
    // disagreeing about who is playing.
    single<MusicPlayerService> { get<PlaybackRouter>() }

    // What the desktop sees of the player: MPRIS on Linux, the platform's own
    // elsewhere. createdAtStart because nothing composes it -- a media session is
    // not a widget, and a launcher whose keys only work once somebody has opened
    // the right screen is a launcher whose keys do not work.
    //
    // It claims no device, so it neither competes with the engine nor depends on
    // one being open, and a desktop with no session bus simply gets nothing.
    single(eager = true) {
        MediaSessionBridge(
            player = get(),
            scope  = get(),
            artDir = get<Path>().resolve("media-session"),
        ).also { it.start() }
    }

    // Wallpaper transcode. A singleton because the work runs in the app scope and
    // outlives the settings screen: the picker has to find the transcode it started
    // still there (and still cancellable) after a trip through another screen.
    single {
        BackgroundOptimizer(
            cacheDir = get<Path>().resolve("background-cache"),
            scope    = get(),
        )
    }
    // Where a picked wallpaper is taken in: set where it lies, transcoded once where it is video taller than the screen.
    single<WallpaperIntake> { DesktopWallpaperIntake(get(), get(), get<Path>().resolve("background-cache"), get()) }
    single<HostActions> { DesktopHostActions(get()) }
}

// ─── Launcher ────────────────────────────────────────────────────────────────

/**
 * The launcher itself, started by the entry point in Main.kt once the log directory is named.
 * It lives apart from the entry so that what this file sets up as the JVM loads it, [ui]
 * and whatever that reaches, comes after that line rather than before it.
 */
@OptIn(ExperimentalResourceApi::class)
fun runLauncher(args: Array<String>) {
    val pre = GuiBootstrap.preWindow()

    // Opening the windowing system is CAUGHT, and that matters more than it looks.
    //
    // Everything in here can fail on a machine nobody here will ever see: a desktop missing a library the windowing
    // system loads at run time, a graphics stack this cannot draw on. Uncaught, it went to the default handler,
    // which reports it and then puts up a modal dialog, and a modal dialog does not return: the process SAT there.
    // Measured against a real set, the launcher that handed the start over then waited out its whole ninety seconds
    // and killed it, and the person watched a crash dialog for a minute and a half before the old version came back.
    // Caught here, the same failure is reported and the process is gone in a moment, which is what lets whoever is
    // waiting act on it.
    val host = runCatching { openWindowSystem(pre.core.initialPaths.dataDir) }.getOrElse { failure ->
        couldNotStart(pre, "The launcher could not open a window", failure)
        exitProcess(1)
    }
    val platform = host.platform
    StallProbe.install(platform)
    PreviewLoop.install(platform)
    val app = host.app
    val surface = host.surface
    val clipboard = host.clipboard

    // Boot straight into recovery when asked (env NEXIRA_RECOVERY / --recovery /
    // a one-shot marker), for a launcher that starts wrong but does not crash.
    // Recovery needs only the data dir, so we skip the whole boot -- services, vault,
    // network -- and a broken module cannot take the recovery surface down with it.
    val recovery = RecoveryEntry.resolve(pre.core.initialPaths.dataDir, args)
    if (recovery) UiRecoverySignal.requestRecovery()

    // What the boot thread hands the window. The launcher's services are kept apart in
    // [graph] from the moment the boot built it, whether or not the boot then got as
    // far as ready, and is handed down from here, never registered globally.
    val bootOutcome = MutableStateFlow<BootOutcome?>(null)
    // The update a launcher set to update at start waits for on the loading screen.
    val startupUpdate = StartupUpdate()
    val graph = AtomicReference<LauncherGraph?>(null)

    // Process-lifetime teardown. Puppet and the services come up on the boot thread but
    // are torn down once here at process exit -- NOT from a composition
    // DisposableEffect, which also fires when the shell is disposed on a crash
    // and would then close the services under the recovery restart (the next
    // `application {}` would read them closed). The explicit
    // exitProcess below routes every exit through this hook.
    Runtime.getRuntime().addShutdownHook(
        Thread {
            val _ = runCatching { PuppetServerLoader.instance.stop() }
            val _ = runCatching { graph.get()?.close() }
        },
    )

    // Boot inversion: the window goes up FIRST (ShellHost renders the
    // threshold), and everything slow -- pending data-dir move, migration
    // detect, the services -- runs here behind the live boot
    // screen. Daemon thread so a user closing the window mid-boot is not
    // held hostage by a stuck phase.
    val bootStage   = MutableStateFlow(BootStage.Files)
    // Dev knob: -Dnexira.boot.slowMs=800 stretches each phase so the
    // threshold can actually be looked at on a warm machine.
    val slowMs = System.getProperty("nexira.boot.slowMs")?.toLongOrNull() ?: 0L
    if (!recovery) thread(name = "nexira-boot", isDaemon = true) {
        runCatching {
            GuiBootstrap.completeBoot(pre, { ui(it, platform, app, surface, clipboard) }) { phase ->
                bootStage.value = phase.toStage()
                if (slowMs > 0) Thread.sleep(slowMs)
            }.also { graph.set(it.graph) }
        }.mapCatching { result ->
            // Puppet mode: opt-in localhost HTTP control surface for automated
            // UI driving (see dev.hivens.ui.puppet.PuppetServerLifecycle + Loader).
            // Two-layer gating: build-time SPI (RealPuppetServer ships only when
            // -PauraPuppetPort=N is on the Gradle command line) + runtime system
            // property (-Dnexira.puppet.port=N must be set to actually bind).
            // MUST run after the services so PuppetRegistry-using Composables can resolve
            // their dependencies, and before Ready is published so the server is
            // already listening when the first shell Composable registers itself
            // (the threshold overlay registers nothing).
            PuppetServerLoader.instance.startIfRequested()
            // The pack registry opens its database on first use, so it is used here,
            // on this thread: the first screen to read it would otherwise open it on
            // the UI thread. Whatever goes wrong is the registry's to report, and it
            // is no reason to stop the boot.
            val _ = runCatching { result.graph.get<IPackRepository>().observe() }
            // A menu entry left naming an AppImage that was reinstalled or moved points at this one again.
            val _ = result.graph.get<DesktopIntegration>().healEntry()
            // What the shell is drawn and worded in is made by the modules on its first read, and
            // the language module reads its tables cold for it, so that is done here too, on this
            // thread, and the shell's first composition finds it made.
            val _ = runCatching { prepareLook(result.graph) }
            awaitStartupUpdate(startupUpdate, result.graph)
            result
        }.onSuccess { result ->
            bootStage.value   = BootStage.Done
            bootOutcome.value = BootOutcome.Ready(result)
            // Training run for the class archive: -Dnexira.trainAndExit=<ms> boots
            // to a rendered shell, waits for the first frames so the UI path's
            // classes are actually loaded, then exits CLEANLY. The clean exit is
            // the point -- CDS writes the archive at VM exit, so a killed process
            // leaves nothing behind. Opt-in only; a normal run never sets it.
            System.getProperty("nexira.trainAndExit")?.let { raw ->
                val settleMs = (raw.toLongOrNull() ?: 3_000L).coerceIn(0L, 60_000L)
                thread(name = "nexira-train-exit", isDaemon = true) {
                    Thread.sleep(settleMs)
                    LoggerFactory.getLogger("Main")
                        .info("trainAndExit: boot complete, exiting to flush the class archive")
                    exitProcess(0)
                }
            }
        }.onFailure { e ->
            LoggerFactory.getLogger("Main").error("Boot failed before the shell could start", e)
            val _ = runCatching {
                val reporter = pre.crashReporter.get()
                reporter.saveToDisk(reporter.generate(e, Thread.currentThread()))
            }
            bootOutcome.value = BootOutcome.Failed(e)
        }
    }

    // A throw out of here is the interface never having started: the window could not be opened or could not be
    // drawn on. Reported and then EXITED, because the alternative was measured: the launcher threw, nothing was on
    // screen, and the process stayed up on its own non-daemon threads holding the single-instance lock, so the next
    // start found an invisible one already running. A launcher with no interface is a launcher that is over.
    val outcome = runCatching { runShellWithRecovery(pre, bootOutcome, bootStage, startupUpdate, platform, app, surface) }
    outcome.onFailure { failure -> couldNotStart(pre, "The launcher could not run its interface", failure) }

    // The loop returns when the last window closes or somebody quits. Exit explicitly: lingering non-daemon threads
    // (the tray, HTTP pools) must not keep a quit launcher alive as a zombie process.
    //
    // Giving up on the interface counts as a failure here even though the loop returned normally, because it IS one
    // and because of who reads the number: the installed launcher treats a clean exit from a set that never reported
    // up as somebody quitting at the threshold and leaves the update in place, so a set whose interface will not
    // compose has to say so or it is kept and fails the same way at every start.
    val gaveUp = outcome.getOrDefault(true)
    exitProcess(if (gaveUp) 1 else 0)
}

/** The windowing system, the application made of its windows, and the kind of surface every one of them carries. */
private class WindowSystem(
    val platform: Platform,
    val app: AppWindows<ComposeUi>,
    val surface: WindowSurface,
    /**
     * The one the interface copies to, carried from here because the toolkit needs it before the services exist.
     * Null where the assembly brought nothing that holds a clipboard.
     */
    val clipboard: Clipboard?,
)

/**
 * Opens the windowing system and the application of windows on it, or throws saying which part would not.
 *
 * On the thread the process started on, which is the one a windowing system allows, and before the boot thread,
 * because the services are declared with the application among them and the boot is what builds those.
 */
private fun openWindowSystem(dataDir: java.nio.file.Path): WindowSystem {
    // Every contract here finds its own provider on the class path, so this names no windowing system and no
    // library of one: what the launcher talks to is decided by which providers the assembly brings, and swapping
    // one is a line in a build file rather than a line here. The windowing system is asked for first and on this
    // thread, because the provider starts it as it is made.
    val platform = Platform.found
    // How this machine can be drawn on, asked BEFORE any window is opened.
    //
    // A window belongs to the kind of graphics surface it was made with and no system lets that be changed after,
    // so the choice cannot wait until a drawing target fails: by then there is a window of the wrong kind on
    // screen. Measured on Windows 11 with no graphics driver: the GL context is created, because the system has
    // shipped an OpenGL of its own since the nineties, and Skia then refuses to work with something that old. The
    // launcher did not start at all, which is the one outcome worth any amount of trouble to avoid.
    val gpu = GlDrawTargets.usable(dataDir.resolve("cache").resolve("gl-probe.attempt"))
    val drawing: DrawTargets = if (gpu) GlDrawTargets() else SdlSurfaceDrawTargets()
    // What it draws with. Which windowing system it talks to is the provider's own word for its own backends, and
    // nothing above a provider reads one, so the provider says it in the log and this says what was drawn through.
    RenderBackend.publish(if (gpu) RenderBackend.OPENGL else RenderBackend.SOFTWARE)
    val surface = if (gpu) WindowSurface.OpenGL else WindowSurface.None
    // Taken once, here, so the toolkit and every consumer hold the same clipboard: asked for twice they would hold
    // two, and the toolkit would keep its own whatever the services held. Absent where the assembly brought nothing
    // that holds a clipboard, and then nothing copies, which every caller already allows for.
    val clipboard: Clipboard? = Clipboard.found?.let { OnTheSystemThread(it, platform) }
    return WindowSystem(
        platform = platform,
        app = AppWindows(
            platform = platform,
            windows = Windows.found,
            targets = drawing,
            // The pointer's shape comes from the person's own cursor theme, asked for by meaning. The toolkit is the
            // one thing still named outright: what an interface is written in is what the application chose to write
            // it in, and this one is Compose, which is also what [ComposeUi] says in the type above.
            toolkit = ComposeToolkit(platform, Cursors.found, clipboard),
            typing = TextInput.found,
        ),
        surface = surface,
        clipboard = clipboard,
    )
}

/**
 * The launcher got no interface at all: says so in the log, saves a report, and shows it to the person where there
 * is nobody else to tell.
 *
 * The dialog is skipped when a launcher handed this start over, and that is the point of this function rather than
 * a detail of it. That launcher is watching for this one to say it is up, it has this one's output, and it will put
 * the version back by itself. A modal dialog then tells the person about a version that is about to be replaced
 * anyway, and holds the process while the one waiting counts out its timeout. Started by a person instead, nobody
 * else is watching and the dialog is the only way they learn anything at all.
 */
private fun couldNotStart(pre: GuiBootstrap.PreBoot, what: String, failure: Throwable) {
    LoggerFactory.getLogger("Main").error(what, failure)
    val saved = runCatching {
        val reporter = pre.crashReporter.get()
        val report = reporter.generate(failure, Thread.currentThread())
        report to reporter.saveToDisk(report)
    }.onFailure { LoggerFactory.getLogger("Main").error("The crash report could not be saved either", it) }.getOrNull()
    if (System.getProperty(SetHandOff.HEALTH_PROPERTY).isNullOrBlank()) {
        saved?.let { (report, file) ->
            runCatching { CrashNotice.show(report, file, pre.core.initialPaths.dataDir) }
                .onFailure { LoggerFactory.getLogger("Main").error("The crash could not be told to the desktop either", it) }
        }
    }
}

/**
 * Waits on the loading screen for the update a launcher set to update at start finds coming, and starts the launcher
 * again in it once it is made. Whatever goes wrong here costs the wait and nothing else.
 */
private fun awaitStartupUpdate(startupUpdate: StartupUpdate, graph: LauncherGraph) {
    runCatching {
        val mode = graph.get<ISettingsService>().getSettings().launcherUpdates
        val outcome = runBlocking { startupUpdate.await(graph.get<LevelScope>(), mode) }
        if (outcome == StartupUpdate.Outcome.Restart) graph.get<LevelScope>().findCommand(UpdateKeys.Restart)?.run(Unit)
    }.onFailure { LoggerFactory.getLogger("Main").warn("The update at start could not be waited for, the launcher starts as it is", it) }
}

/**
 * Runs the launcher's interface, and puts it back when it falls over.
 *
 * One window, one loop, from here to process exit. The window is opened before the services exist, so the boot can be
 * drawn behind it, and it is never made again: a crash takes the tree down and a fresh one goes into the window that
 * stayed, which is what keeps the recovery from flashing the window and from having the window manager place it
 * somewhere new.
 *
 * It used to re-enter Compose Desktop's `application {}` for each restart, because that call owned the thread and
 * returned when the window closed. The windowing system allows one owner of its thread and one pump, so there is
 * nothing to re-enter: the loop runs once, and the recovery happens inside it.
 *
 * [UiRecoverySignal] bounds the restarts: a crash loop latches safe mode, which is the recovery surface rather than
 * the shell, and a crash while already in safe mode falls back to the terminal crash dialog. The data dirs and the
 * launcher's services live outside all of it, so a restart keeps the person's data, session, audio playback and
 * history. Only what the composition held is lost.
 *
 * Answers whether the interface was GIVEN UP ON, which the loop ending cannot say by itself: the last window closing
 * because the person closed it and because nothing would compose in it look the same from here, and they must not
 * leave the process reporting the same thing.
 */
private fun runShellWithRecovery(
    pre: GuiBootstrap.PreBoot,
    bootOutcome: MutableStateFlow<BootOutcome?>,
    bootStage: MutableStateFlow<BootStage>,
    startupUpdate: StartupUpdate,
    platform: Platform,
    app: AppWindows<ComposeUi>,
    surface: WindowSurface,
): Boolean {
    val log = LoggerFactory.getLogger("ShellRecovery")
    // Where the frame the widgets draw can be grabbed. One per window, written as the bar lays itself out and read
    // by the window manager before a press reaches anything drawn.
    val regions = FrameRegions()
    val chrome = WindowChromeHooks(defaultClose = { app.quit() })
    val boot = pre.boot.join()
    val words = ShellLookValues.Words.atBoot(boot)

    val frame = pre.document().startComposition?.frame ?: Frame()
    val ownFrame = ownFrameAllowedBy(frame, wmLeavesFrame = true)

    var restarts = 0
    var lastCrash: Throwable? = null
    // Set where safe mode itself crashed: the interface is given up on, and this is shown after the loop ends, off
    // the thread the windowing system owns.
    var fatal: Pair<CrashReporter.CrashReport, java.io.File>? = null
    // Whether the interface was given up on, as opposed to the person having closed the launcher. The two end the
    // loop the same way and must not leave the process saying the same thing, because the installed launcher reads a
    // clean exit before the set reported up as a quit at the threshold and leaves the update in place.
    var gaveUp = false

    lateinit var opening: OpeningFrame

    // Up: the installed launcher that handed this start over stops waiting once a frame has actually been DRAWN.
    //
    // It used to be told once the boot had finished, which is a different and much later event, and it was told only
    // on the boot's SUCCESS path. So the one surface built for a launcher that starts wrong never reported at all:
    // recovery skips the boot thread entirely, so nothing wrote the file, and after its wait the installed launcher
    // killed the recovery window the person was looking at and pointed back at the version before. A boot that
    // failed behind a window showing the failure went the same way, and the update took the blame for the data.
    //
    // A drawn frame rather than a window opened, because an open window that never draws is the one thing the wait
    // exists to catch, and the frame listener is let go of at once so an ordinary frame costs nothing afterwards.
    var firstFrame: PlatformSubscription? = null
    firstFrame = platform.onFrame {
        firstFrame?.cancel()
        firstFrame = null
        SetHandOff.reportUp()
    }

    /** What is drawn in the window now: the recovery surface where one is latched or asked for, the shell otherwise. */
    fun content(window: Window, isRestart: Boolean): ComposeUi {
        val reason = UiRecoverySignal.recoveryReason.value
        val crash = lastCrash
        return ComposeUi {
            if (reason != UiRecoverySignal.RecoveryReason.None) {
                RecoveryScreen(
                    dataDir = pre.core.initialPaths.dataDir,
                    logsDir = pre.core.initialPaths.logsDir,
                    reason = reason,
                    crash = crash,
                    onExit = { app.quit() },
                    words = recoveryWords(boot),
                    boot = boot,
                )
            } else {
                ShellHost(
                    window = window,
                    regions = regions,
                    pre = pre,
                    outcomeFlow = bootOutcome,
                    stageFlow = bootStage,
                    startupUpdate = startupUpdate,
                    opening = opening,
                    frame = frame,
                    ownFrame = ownFrame,
                    chrome = chrome,
                    quit = { app.quit() },
                    isRestart = isRestart,
                )
            }
        }
    }

    /**
     * The interface fell over. Decides what goes back into the window, from the same signal the old restart loop
     * read, and gives up on the interface where safe mode itself crashed.
     */
    fun fellOver(window: AppWindow<ComposeUi>, crash: Throwable) {
        val safe = UiRecoverySignal.safeMode.value
        lastCrash = crash
        restarts++
        log.error(if (safe) "Safe-mode window crashed, giving up" else "Shell composition crashed, attempting recovery", crash)
        // The gallery composes another module's widget in a second composition beside the one being measured, which
        // is the only place the launcher does that, so what it was doing is the first thing to know about a crash
        // nothing could reproduce on a bench.
        log.warn("At the crash, {}", PreviewDiagnostics.line())

        // A crash that ran through a widget module's code is the module's. Switching it off before the restart is
        // what makes the restart work, where retrying the same crash would only count down to safe mode. The crash
        // still counts: if the module was not the whole story, safe mode is still the floor.
        if (!safe) {
            val services = (bootOutcome.value as? BootOutcome.Ready)?.result?.graph
            runCatching {
                val modules = services?.find<WidgetModules>()
                modules?.culpritOf(crash)?.let { modules.switchOffAfterCrash(it, crash) }
            }.onFailure { log.warn("Could not trace the crash to a widget module", it) }
            val again = UiRecoverySignal.crashesSinceHealthy() > 0
            runCatching { services?.find<InterfaceRestartLog>()?.record(again) }
                .onFailure { log.warn("Could not tell the modules the interface starts over after a crash", it) }
            runCatching { services?.find<CompositionWindows>()?.closeAfterCrash() }
                .onFailure { log.warn("Could not close the windows opened beside the main one", it) }
        }

        val saved = runCatching {
            val reporter = pre.crashReporter.get()
            val report = reporter.generate(crash, Thread.currentThread())
            report to reporter.saveToDisk(report)
        }.getOrNull()

        /**
         * Puts a fresh interface in the window that stayed, and gives up where even that will not compose.
         *
         * The second throw has to be caught right here. It happens while the first crash is still being reported, so
         * letting it out reaches nothing but a log line: the window then closes as one with no interface in it, the
         * loop ends, and the whole thing looks exactly like the person having closed the launcher. No crash dialog,
         * and an exit code the installed launcher reads as a clean quit rather than as a set that could not run.
         */
        fun putBack() {
            runCatching { window.reopen(content(window.window, isRestart = true)) }
                .onFailure { second ->
                    log.error("A fresh interface would not compose either, giving up on the interface", second)
                    fatal = saved
                    gaveUp = true
                    app.quit()
                }
        }

        when (UiRecoverySignal.recordShellCrash(crash = crash)) {
            ShellRecovery.RETRY -> {
                log.warn("Restarting the interface with a fresh composition in the window that stayed")
                UiRecoverySignal.markRecovered()
                putBack()
            }
            ShellRecovery.SAFE_MODE -> {
                log.warn("Crash loop detected, falling back to safe mode")
                putBack()
            }
            ShellRecovery.FATAL -> {
                log.error("Safe mode itself crashed, giving up on the interface")
                fatal = saved
                gaveUp = true
                app.quit()
            }
        }
    }

    app.run {
        // The screens, asked on the thread the windowing system allows and nowhere else. Where the window opens and
        // what the readouts say the screen is are the same one answer, so it is read once here and read again whenever
        // the system says the screens changed, which is a monitor plugged in, unplugged or set to another mode.
        val screens = runCatching { platform.displays() }
            .onFailure { log.warn("The system said nothing about its screens, the window opens where the document asks", it) }
            .getOrDefault(emptyList())
        screensSeen(screens)
        val _ = platform.listen { event ->
            if (event is PlatformEvent.DisplaysChanged) screensSeen(runCatching { platform.displays() }.getOrDefault(emptyList()))
        }
        opening = openingOf(pre, frame, screens)
        val window = open(
            spec = mainWindowSpec(frame, opening, ownFrame, words.strings(NexiraStrings.NAMESPACE), surface),
            content = ComposeUi {},
            onCloseRequest = { chrome.onCloseRequest() },
            onCrash = { which, crash -> fellOver(which, crash) },
        )
        // The window wears the frame its widgets draw, so the window manager is told where that frame is instead of
        // the interface moving the window itself.
        if (ownFrame) window.window.useFrameRegions(regions, GRIP_PIXELS)
        window.reopen(content(window.window, isRestart = restarts > 0))
    }

    // Off the loop: a dialog opened inside it would be drawn by a toolkit the thread no longer belongs to.
    fatal?.let { (report, file) ->
        runCatching { CrashNotice.show(report, file, pre.core.initialPaths.dataDir) }
            .onFailure { log.error("The crash could not be told to the desktop either", it) }
    }
    return gaveUp
}

/** How wide the band along each edge of a window that draws its own frame is, in pixels. */
private const val GRIP_PIXELS = 6

/**
 * A clipboard that may be asked from any thread, over one that may not.
 *
 * The contract says every call belongs on the windowing system's thread, and holding every caller to that would put
 * the system's threading rule in front of code that shares a file with Android, where there is no such system. So the
 * rule is answered here, in the one place that already knows both: a copy is handed to that thread and not waited
 * for, since a command is fire and forget, and a read runs there and is waited for, since there is an answer to carry
 * back. Already on it, both run as they are, which is the common case: almost everything that asks is drawing.
 */
private class OnTheSystemThread(
    private val held: Clipboard,
    private val platform: Platform,
) : Clipboard {

    override fun put(text: String) {
        if (platform.onMain()) held.put(text) else platform.main.dispatch(EmptyCoroutineContext) { held.put(text) }
    }

    override fun text(): String? = answered { held.text() }

    override fun hasText(): Boolean = answered { held.hasText() } ?: false

    private fun <T> answered(body: () -> T): T? {
        if (platform.onMain()) return body()
        val answer = CompletableFuture<T>()
        platform.main.dispatch(EmptyCoroutineContext) {
            try {
                answer.complete(body())
            } catch (e: Throwable) {
                answer.completeExceptionally(e)
            }
        }
        // Bounded, because what is being waited for is the thread that draws: if it is not free in this long,
        // something is holding it that a clipboard should not wait behind.
        return runCatching { answer.get(2, TimeUnit.SECONDS) }.getOrNull()
    }
}
