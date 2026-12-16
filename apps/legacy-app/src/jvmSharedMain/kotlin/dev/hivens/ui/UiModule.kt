package dev.hivens.ui

import dev.hivens.ui.notifications.post
import dev.hivens.widget.api.NoticeKeys
import dev.hivens.notices.api.Notices
import dev.hivens.accounts.AccountsHost
import dev.hivens.accounts.TwoFactorLaunchGate
import dev.hivens.activity.api.Activity
import dev.hivens.activity.api.ActivityKeys
import dev.hivens.background.api.BackgroundKeys
import dev.hivens.background.api.BackgroundSettings
import dev.hivens.background.api.IdleWallpaperIntake
import dev.hivens.background.api.WallpaperIntake
import dev.hivens.console.api.ConsoleKeys
import dev.hivens.console.api.ConsoleSettings
import dev.hivens.core.activity.ActivityRegistry
import dev.hivens.core.api.interfaces.IPackRepository
import dev.hivens.core.api.interfaces.ISettingsService
import dev.hivens.core.api.interfaces.ReadingLanguage
import dev.hivens.files.readUtf8
import dev.hivens.core.security.SslBypassStore
import dev.hivens.core.update.PackUpdateStatusHub
import dev.hivens.launcher.PackInstallService
import dev.hivens.launcher.di.LauncherGraph
import dev.hivens.launcher.instance.InstanceContentUpdater
import dev.hivens.launch.LauncherController
import dev.hivens.launcher.network.CertificateTrustGate
import dev.hivens.launcher.network.UpstreamSite
import dev.hivens.launcher.platform.PlatformPaths
import dev.hivens.launcher.sources.SourceWorks
import dev.hivens.launcher.update.ApplyRecovery
import dev.hivens.launcher.update.PackAutoUpdateService
import dev.hivens.net.api.NetKeys
import dev.hivens.news.api.NewsKeys
import dev.hivens.notices.api.NoticesKeys
import dev.hivens.notices.api.PersistedNotification
import dev.hivens.packs.PacksHost
import dev.hivens.wardrobe.WardrobeHost
import dev.hivens.pages.api.read
import dev.hivens.services.ContributedServices
import dev.hivens.services.Declarations
import dev.hivens.services.LevelServices
import dev.hivens.services.LevelServicesHost
import dev.hivens.services.Maker
import dev.hivens.services.SettingsStores
import dev.hivens.services.find
import dev.hivens.services.get
import dev.hivens.system.api.HostActions
import dev.hivens.system.api.HostSystemKeys
import dev.hivens.system.api.NoHostActions
import dev.hivens.ui.accounts.ClientAccountsHost
import dev.hivens.ui.activity.ActivityCommands
import dev.hivens.ui.activity.ActivityDriver
import dev.hivens.ui.activity.SelectionRegistry
import dev.hivens.ui.activity.activityFeed
import dev.hivens.ui.activity.perform
import dev.hivens.ui.background.BackgroundManager
import dev.hivens.ui.background.BackgroundWrites
import dev.hivens.ui.bootstrap.PackStartup
import dev.hivens.ui.customization.CustomizationManager
import dev.hivens.ui.customization.CustomizationStore
import dev.hivens.ui.customization.carryRailLookIntoPresets
import dev.hivens.ui.debug.DebugOverlayState
import dev.hivens.ui.diag.RenderBackend
import dev.hivens.ui.diag.Screens
import dev.hivens.ui.host.CompositionWindows
import dev.hivens.ui.host.HostWords
import dev.hivens.ui.host.InterfaceRestartLog
import dev.hivens.ui.host.LauncherHostAccess
import dev.hivens.ui.host.WindowPolicy
import dev.hivens.ui.host.WindowRegistry
import dev.hivens.ui.host.loadersOf
import dev.hivens.ui.host.sourceWorksOf
import dev.hivens.launch.runtime.loader.LoaderRegistry
import dev.hivens.ui.i18n.NexiraStrings
import dev.hivens.ui.layout.DocumentStore
import dev.hivens.ui.layout.INTERFACE_STEPS_FILE
import dev.hivens.ui.layout.carryEditorIn
import dev.hivens.ui.layout.carryEffectsIn
import dev.hivens.ui.layout.carryModulesIn
import dev.hivens.ui.layout.carryResidentsIn
import dev.hivens.ui.logic.TwoFactorMarks
import dev.hivens.ui.navigation.LauncherConfigs
import dev.hivens.ui.navigation.MainWindowRequests
import dev.hivens.ui.navigation.NavRequests
import dev.hivens.ui.news.hostNewsChannels
import dev.hivens.ui.notifications.CorePart
import dev.hivens.ui.notifications.CoreProblem
import dev.hivens.ui.notifications.CoreProblems
import dev.hivens.ui.notifications.IndicationCenter
import dev.hivens.ui.notifications.LaunchTarget
import dev.hivens.ui.notifications.NotificationArchiveStore
import dev.hivens.ui.notifications.NotificationCenter
import dev.hivens.ui.notifications.NotifiedCoreProblems
import dev.hivens.ui.notifications.drivers.InstallDriver
import dev.hivens.ui.notifications.drivers.LaunchDriver
import dev.hivens.ui.notifications.drivers.PackUpdateDriver
import dev.hivens.ui.packs.ClientPacksHost
import dev.hivens.ui.packs.withdrawNoticesOfInstalledPacks
import dev.hivens.ui.platform.SystemActions
import dev.hivens.clipboard.api.Clipboard
import dev.hivens.pack.ui.kit.openInBrowser
import dev.hivens.ui.screens.PackScreens
import dev.hivens.ui.settings.LegacySettingsThroughService
import dev.hivens.settings.files.SettingsDomainFiles
import dev.hivens.ui.theme.Backdrop
import dev.hivens.ui.utils.ConsoleSettingsStore
import dev.hivens.ui.utils.PreferenceWriter
import dev.hivens.ui.widgets.Commands
import dev.hivens.ui.widgets.Sources
import dev.hivens.ui.widgets.backdrop.BackdropKeys
import dev.hivens.ui.widgets.modules.CompiledModules
import dev.hivens.ui.widgets.modules.HostTakenContributions
import dev.hivens.ui.widgets.modules.WidgetModuleHost
import dev.hivens.ui.widgets.modules.WidgetModules
import dev.hivens.ui.widgets.modules.broughtIn
import dev.hivens.ui.widgets.modules.hostTakenWords
import dev.hivens.ui.widgets.modules.moduleGraph
import dev.hivens.ui.widgets.modules.offerAsLauncher
import dev.hivens.ui.widgets.services.IdlePlayer
import dev.hivens.ui.widgets.services.MusicPlayerService
import dev.hivens.ui.widgets.services.PlaybackKeys
import dev.hivens.ui.widgets.shell.ShellKeys
import dev.hivens.ui.widgets.shell.withCarriedRailLook
import dev.hivens.ui.widgets.state.HeldWidgetStates
import dev.hivens.ui.widgets.state.WidgetStateFlushHook
import dev.hivens.ui.widgets.state.WidgetStateGc
import dev.hivens.ui.widgets.state.WidgetStateStore
import dev.hivens.widget.api.AppWindowKeys
import dev.hivens.module.api.BringIn
import dev.hivens.module.api.CompiledModule
import dev.hivens.widget.api.CompositionKeys
import dev.hivens.scope.FactoryFailures
import dev.hivens.widget.api.InterfaceDocument
import dev.hivens.widget.api.InterfaceKeys
import dev.hivens.widget.api.InterfaceRestarts
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.ModuleKeysResult
import dev.hivens.module.api.ModuleList
import dev.hivens.widget.api.SystemKeys
import dev.hivens.module.api.TakenContributions
import dev.hivens.widget.api.TakenWords
import dev.hivens.scope.CommandRegistry
import dev.hivens.scope.SourceRegistry
import dev.hivens.widget.api.WidgetRegistry
import dev.hivens.scope.LevelScope
import dev.hivens.widget.api.WidgetServiceRegistry
import dev.hivens.widget.api.WidgetStates
import dev.hivens.widget.api.WindowInputs
import dev.hivens.widget.api.WindowKeys
import dev.hivens.widget.api.WindowState
import dev.hivens.scope.command
import dev.hivens.scope.flowSource
import dev.hivens.scope.hostServices
import dev.hivens.scope.registerModuleKeys
import dev.hivens.widget.model.Document
import dev.hivens.services.ScopeLevel
import dev.hivens.widget.model.Composition
import dev.hivens.widget.model.CompositionName
import dev.hivens.widget.model.Config
import dev.hivens.widget.model.ConfigId
import dev.hivens.widget.model.StandardDocument
import dev.hivens.scope.DataSource
import dev.hivens.widget.model.instanceIdsIn
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import kotlin.coroutines.CoroutineContext
import kotlin.reflect.KClass
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import dev.hivens.editor.EditorSession
import dev.hivens.launcher.SettingsService

/**
 * What each level of the scope tree makes for itself: one per level, closed with it,
 * and what is read of that level's own services there.
 */
fun Declarations.levelServices() {
    // One per window each, so a second window has a state of its own and the two
    // stay independent.
    //
    // A screen asked for from inside the window, by a card or a link, lands in
    // the window's own history. One from outside every window goes through
    // MainWindowRequests instead.
    at(ScopeLevel.Window) { NavRequests() }
}

/**
 * The host's services the interface is made of, whatever the host, declared into [graph] beside the engine's.
 *
 * What differs between hosts comes in as arguments: the registry of widgets compiled into
 * the build (generated per target), how modules are loaded from the widgets directory, any
 * commands only that host can run, and how many windows it can show. Everything else a
 * host binds on its own.
 *
 * [compiled] is every module compiled into the build. Which of them, and which of the
 * jars in the widgets directory, bring their keys in is the document's decision: see
 * [moduleKeys].
 */
fun Declarations.uiCore(
    graph: LauncherGraph,
    builtIn: WidgetRegistry,
    moduleHost: (widgetsDir: Path, dataDir: Path) -> WidgetModuleHost,
    platformCommands: Maker.(CommandRegistry) -> Unit = {},
    /** The keys only the platform answers, registered beside the launcher's own. */
    platformSources: (SourceRegistry) -> Unit = {},
    /** What of its own the platform offers every module beside [HostOffers], a phone's application context say. */
    platformOffers: List<KClass<*>> = emptyList(),
    windowPolicy: WindowPolicy = WindowPolicy.Unlimited,
    compiled: List<CompiledModule> = CompiledModules,
) {
    // The windows the launcher has open. One for the process: it outlives a shell
    // restarted after a crash, and each window leaves it as its shell goes.
    single { WindowRegistry(windowPolicy) }
    // The interface's starts over after a crash, which modules that keep what was shown read.
    single { InterfaceRestartLog() }
    // The standard document, the one the launcher ships: what the store draws where the person has none of their own,
    // and what the editor puts back. Nothing a window is made from: that is the store's document.
    single<Document> { StandardDocument.load() }
    // The document drawn, the person's own where they have one.
    single {
        val preferences: PreferenceWriter = get()
        DocumentStore(file = get<Path>().resolve(DocumentStore.FILE), standardOf = { get<Document>() }, save = preferences::write).also { store ->
            // Before anything reads which modules the document names: a document saved before the editor was a module
            // of its own names none, and gets it once.
            carryEditorIn(store, get<Path>().resolve(INTERFACE_STEPS_FILE))
            carryModulesIn(store, get<Path>().resolve(INTERFACE_STEPS_FILE))
            carryEffectsIn(store, get<Path>().resolve(INTERFACE_STEPS_FILE))
            carryResidentsIn(store, get<Path>().resolve(INTERFACE_STEPS_FILE))
        }
    }
    // The same document as the kernel says it, which the host offers the modules that arrange the interface.
    single<InterfaceDocument> { get<DocumentStore>() }
    // The compositions shown in a window of their own beside the main one, of the document drawn. Kept for the
    // process, so a window stays open while the interface starts over.
    single {
        val store: DocumentStore = get()
        CompositionWindows { store.document.value }
    }
    // Notification actions and drivers navigate here, into the main window.
    single { MainWindowRequests() }


    // What the process does with the launches and the packs whatever the interface draws, started with it: the
    // account a second factor guards, and the packs' repair and update on the way up. The console's lines are the
    // console module's.
    single(eager = true) { TwoFactorMarks(get<LauncherController>().events, get()).also { it.start(get()) } }
    single(eager = true) { BackgroundWrites(get()).also { it.start(get()) } }
    single(eager = true) {
        PackStartup(
            autoUpdate         = get<ISettingsService>().getSettings().autoUpdatePacks,
            recoverInterrupted = { get<ApplyRecovery>().recoverInterrupted() },
            autoUpdatePacks    = { get<PackAutoUpdateService>().runOnce() },
        ).also { it.start(get()) }
    }
    // The one writer for what the interface saves on a click. createdAtStart, so
    // the drain on exit is armed before the first choice is made.
    single(eager = true) {
        PreferenceWriter().also { writer ->
            val drainFor = 3.seconds
            Runtime.getRuntime().addShutdownHook(Thread({ writer.drain(drainFor) }, "nexira-preferences-drain"))
        }
    }
    // What a build before the rail's own selection left in the customization file, the rail's defaults of it.
    // coerceInputValues is the half that matters: every field already has a default, so an unknown key was
    // survivable while an unknown value was not. Coerced, one field takes its default.
    single {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; coerceInputValues = true }
        CustomizationStore(CustomizationManager(get<Path>(), json))
    }
    // One owner of console.json for the three surfaces that read it: the shell's
    // window, Settings > Console and the pack's Logs tab.
    single { ConsoleSettingsStore(get<Path>(), get(), get()) }
    // Dev UI-debug overlay switchboard. Process-lifetime so the toggle survives
    // shell recomposition + the crash-restart loop; inert on release builds.
    single { DebugOverlayState() }

    levelServices()

    // The modules' settings, one file per settings domain, beside the settings file they were
    // split out of, which a domain reads until it has a file and mirrors its old fields into for
    // an older build. That file is written through the settings service, which holds a copy of
    // it. Saved by the writer the interface's other choices go through, off the event thread and
    // in order.
    single {
        val dataDir: Path = get()
        val preferences: PreferenceWriter = get()
        SettingsDomainFiles(
            dir    = dataDir.resolve(SettingsDomainFiles.DIRECTORY),
            legacy = LegacySettingsThroughService(dataDir.resolve(SettingsService.FILE), get(), get()),
            write  = preferences::write,
        )
    }
    single<SettingsStores> { get<SettingsDomainFiles>() }


    // The words every owner ships, the launcher's own and every module's, as the module list
    // changes: what the language module answers its lookups from.
    single<TakenWords> { hostTakenWords(compiled, get<WidgetModules>().state, get()) }

    // What the host says outside a composition, in the words the language module answers at the
    // app level, read there each time they are asked for, since the module makes them there.
    single {
        val host: Maker = this
        HostWords { host.get<LevelScope>() }
    }
    // What the engine fetches in a language, the catalogue's texts and the release notes, is
    // fetched in the language the words are in now, and in the one the settings file names
    // where the document brings no language module.
    single<ReadingLanguage> {
        val words: HostWords = get()
        val settings: ISettingsService = get()
        ReadingLanguage { words.readingOrder ?: listOf(settings.getSettings().locale) }
    }

    // What the core could not do, said in the notification centre in the person's language.
    // A pack said to be missing is taken back once a pack of that id is installed.
    single<CoreProblems> {
        val words: HostWords = get()
        NotifiedCoreProblems(notifications = get(), scope = get()) {
            words.strings(NexiraStrings.NAMESPACE)
        }.also { problems -> withdrawNoticesOfInstalledPacks(get<IPackRepository>().observe(), problems, get()) }
    }


    // Widget kernel registry. The generated object is one source among however
    // many the build carries: the kernel was always meant to accept widgets from
    // outside a single compilation (the validator's rules apply to a reflected
    // method, the processor warns rather than fails on a contract nobody here
    // provides), and the composite is the part that was never written.
    //
    // Order is precedence and the built-in registry comes first, then the widgets
    // of the modules compiled in, then the jars', so a contributed widget cannot
    // take over a kind the application depends on --
    // the shell regions and the sign-in panel are non-removable because a layout
    // without them has no navigation and no way to sign in, and shadowing them
    // by id would be that removal through a side door.
    //
    // The modules can change while the launcher runs: switched off, switched on,
    // the folder read again. The composition reads their state and hears the change;
    // everything outside it asks the registry below, which answers with whatever is
    // current.
    single {
        val dataDir: Path = get()
        val directory = dataDir.resolve(WidgetModules.DIRECTORY)
        WidgetModules(
            directory = directory,
            stateFile = dataDir.resolve("widget-modules.json"),
            json      = get(),
            builtIn   = withCarriedRailLook(builtIn, get<CustomizationStore>().settings),
            scope     = get(),
            host      = moduleHost(directory, dataDir),
            compiled  = compiled,
        )
    }
    single<WidgetRegistry> { get<WidgetModules>().registry }
    // The same modules as the kernel lists them, which the host offers the modules that manage them.
    single<ModuleList> { get<WidgetModules>() }

    // The compiled modules that are in: the ones the document names, read once, the ones those
    // and the jars switched on require, and the ones brought in since.
    single {
        val named = get<DocumentStore>().document.value.modules.toSet()
        ModulesIn(broughtIn(named, compiled, jarsRequire = get<WidgetModules>().state.value.requires))
    }

    // What the modules brought in contribute of the kinds the compiled modules take: the
    // compiled modules in and the jars switched on, as either changes, each contribution with
    // what its own module sees. Every module is handed the kinds it takes, see HostKeys.
    single {
        val host: Maker = this
        HostTakenContributions(
            brought  = get<ModulesIn>().ids,
            compiled = compiled,
            jars     = get<WidgetModules>().state,
            scope    = get(),
            viewOf   = { id -> host.get<HostKeys>().moduleView(id) },
        )
    }
    single<TakenContributions> { get<HostTakenContributions>() }

    // How a module brings in a compiled module the document does not name, which the host
    // offers every module alike. The levels it tells to read the new keys are the app
    // level's, there by the time any module runs.
    single<BringIn> {
        val host: Maker = this
        val words: HostWords = get()
        HostBringIn(
            keys     = get(),
            compiled = compiled,
            modules  = get(),
            app      = { host.find<LevelScope>() },
            nameOf   = { moduleId, key -> words.strings(moduleId).text(key) },
        )
    }

    // Cross-widget service registry (Phase D). One global instance per
    // launcher process. Provider widgets register via provideService
    // from inside their composable body (DisposableEffect-driven
    // lifecycle); consumer widgets read via useService<T>() / its
    // siblings. Wired into the composition root from AppShell so
    // LocalWidgetServiceRegistry resolves before any @Widget renders.
    single { WidgetServiceRegistry() }

    // What the packs module needs from the application around it: the launch notices,
    // and where a missing pack is said.
    single<PacksHost> {
        val driver: LaunchDriver = get()
        ClientPacksHost(
            onLaunched  = { pack -> driver.observe(LaunchTarget(pack)) },
            indications = get(),
            problems    = get(),
            scope       = get(),
        )
    }

    // Where the clients of the game are, which the wardrobe reads the standard skins out of.
    single<WardrobeHost> {
        val paths: PlatformPaths = get()
        object : WardrobeHost {
            override val libraries = paths.librariesDir
            override val retiredClients = paths.clientsDir
        }
    }

    // What the accounts module needs from the application around it: where a failed
    // sign-in or sign-out is said, the writer for the person's choices, and the
    // certificate question about the launcher's own server.
    single<AccountsHost> {
        ClientAccountsHost(
            problems        = get(),
            preferences     = get(),
            certificates    = get(),
            certificateHost = get<UpstreamSite>().certificateHost,
        )
    }

    // The app's keys: the host's own, those of every compiled module the document
    // names, and those of every jar module that is switched on. Made together and
    // complete before the first widget composes, so nothing reads a registry that a
    // module has not reached yet.
    single {
        val appScope: CoroutineScope = get()
        val archive: NotificationArchiveStore = get()
        val center: NotificationCenter = get()
        val backgrounds: BackgroundManager = get()
        val host: Maker = this
        val keys = HostKeys(
            sources = uiDataRegistry(
                activity         = activityFeed(get<ActivityRegistry>().activities, appScope),
                notifications    = archive.log,
                doNotDisturb     = center.doNotDisturb,
                sslBypass        = sslBypassSource(get(), get<UpstreamSite>().certificateHost, appScope),
                background       = backgrounds.settings,
                restarts         = get<InterfaceRestartLog>().restarts,
            ).apply(platformSources),
            // Reactive write side: commands widgets fire via rememberCommand /
            // rememberAction without injecting the backing service. What only some
            // hosts can do is added by the host.
            commands = uiCommandRegistry(
                clearNotifications = { archive.clear() },
                dismissNotifications = { dismissed -> archive.remove { it in dismissed } },
                setDoNotDisturb    = { center.setDoNotDisturb(it) },
                updateBackground   = { change -> backgrounds.update(change) },
                toggleDebugOverlay = get<DebugOverlayState>().takeIf { it.available }?.let { overlay -> overlay::toggle },
                notices            = center,
            ).apply { host.platformCommands(this) },
            services = graph.services.apply {
                // What the host offers the modules, and what each sees, by what it declared it depends on.
                val taken: HostTakenContributions = host.get()
                val scope: CoroutineScope = host.get()
                val modules: WidgetModules = host.get()
                val preferences: PreferenceWriter = host.get()
                offerAsLauncher(
                    services = this,
                    compiled = compiled,
                    jars     = { modules.state.value },
                    dataDir  = host.get(),
                    takenFor = { moduleId -> taken.forModule(moduleId, scope) },
                    save     = preferences::write,
                    platform = platformOffers,
                )
            },
        )
        val modules: WidgetModules = get()
        val words: HostWords = get()
        moduleKeys(
            keys     = keys,
            named    = get<ModulesIn>().ids.value,
            compiled = compiled,
            jars     = jarKeysOf(modules),
            onCrash  = modules::switchOffAfterCrash,
            nameOf   = { moduleId, key -> words.strings(moduleId).text(key) },
        )
        keys
    }
    single { get<HostKeys>().sources }
    single { get<HostKeys>().commands }

    // The root of the scope tree. Its app values are the registries here, and the
    // windows, compositions and pages below it are made by their owners. Under the
    // app's coroutine scope, so a level's work stops at shutdown whoever forgot it.
    // A factory that cannot make its key is said out loud: a core service that did
    // not start leaves Play doing nothing and the library empty, which nobody could
    // tell from a launcher that has no packs.
    //
    // Its services are the launcher's, the host's own and the modules' declared side by
    // side, which close with the launcher's services, so a module's services stop with them.
    //
    // A jar module read again while the launcher runs answers its keys with its new
    // code, and what its old code made is dropped here as it does.
    //
    // The engine installs, updates and reattaches through the sources the catalogue
    // opened under this level, so it is handed them here, before anything is drawn.
    single {
        val appScope: CoroutineScope = get()
        val keys: HostKeys = get()
        LevelScope.app(
            registry = get(),
            services = keys.appServices(graph.app),
            context  = appScope.coroutineContext,
            commands = get(),
            // The host view under each level is the launcher's alone, see LauncherHostAccess.
            access   = LauncherHostAccess,
            failures = reportedTo(get(), keys),
        ).also { app ->
            followModuleReloads(get<WidgetModules>().state, keys, app, appScope)
            followRequirements(get<WidgetModules>().state, compiled, get(), appScope)
            get<SourceWorks>().attach(sourceWorksOf(app))
            get<LoaderRegistry>().attach(loadersOf(app))
        }
    }

    // Per-instance widget runtime state (rememberWidgetState): the store backs the
    // WidgetStateHost local, the GC collector prunes the state of widgets the document
    // no longer holds, and the flush hook lands the debounced write on quit. GC and the
    // flush hook are createdAtStart so they wire up before any stateful widget composes
    // and before exit.
    single { WidgetStateStore(get<Path>().resolve("widget-state.json"), get(), get()) }
    // The same state as the kernel says it to the modules that arrange the interface, with what they hold beside the
    // document, which the host offers under the document's API.
    single { HeldWidgetStates(get()) }
    single<WidgetStates> { get<HeldWidgetStates>() }
    single(eager = true) {
        val documents: DocumentStore = get()
        // What the modules that arrange the interface hold beside the document, which they can bring back.
        val held: HeldWidgetStates = get()
        // The arrangement an older build saved stays on disk as it was, for that build to read, and so does the state
        // of its widgets. Nothing writes that file now, so it is read once.
        val olderFile = get<Path>().resolve(DocumentStore.OLDER_FILE)
        val json: Json = get()
        val olderBuild by lazy { olderLayoutIds(olderFile, json) }
        WidgetStateGc(
            documents      = documents.document,
            writable       = { documents.writable },
            store          = get(),
            scope          = get(),
            alsoReferenced = { held.held()?.plus(olderBuild) },
        )
    }
    single(eager = true) { WidgetStateFlushHook(get()) }

    // The wallpaper settings, one per process because the manager carries the
    // shutdown flush for its debounced writes.
    single { BackgroundManager(get<Path>(), get()) }

    // A preset saved with the rail's selection beside its document carries it into the rail at start, before any
    // module reads the presets, so nothing that reads them has to know the customization file.
    single(eager = true) {
        carryRailLookIntoPresets(get<Path>().resolve(EditorSession.PRESETS), get())
        RailLookCarriedOver
    }

    // Notification subsystem: data-only state holders (Center +
    // Registry) are pure singletons; LaunchDriver bridges them to
    // LauncherController for both pack and SC-server flows (the
    // observer is keyed by LaunchTarget so the same singleton handles
    // both kinds of launches without aliasing notifications).
    // Durable message log feeding the notification-history widget. Disk-backed
    // (<dataDir>/notifications.json), survives auto-dismiss + restart.
    single {
        val dataDir: Path = get()
        NotificationArchiveStore(
            file  = dataDir.resolve("notifications.json"),
            json  = get(),
            scope = get(),
        )
    }
    single {
        val settings: ISettingsService = get()
        val preferences: PreferenceWriter = get()
        NotificationCenter(
            archive             = get<NotificationArchiveStore>()::record,
            // Seed the popup-mute from the persisted preference and write the
            // flip back, so "do not disturb" survives a restart.
            initialDoNotDisturb = settings.getSettings().doNotDisturb,
            persistDoNotDisturb = { value ->
                preferences.write("do not disturb") { settings.updateSettings { it.copy(doNotDisturb = value) } }
            },
        )
    }
    single { IndicationCenter() }
    // One account of what the launcher is doing, read by the activity surface.
    // Redaction, rate limiting and the caps are the registry's own contract --
    // see its KDoc for why each is load-bearing on permanent chrome.
    single { ActivityRegistry(scope = get()) }
    // Turns the capabilities the registry advertises back into calls. Kept
    // out of the model on purpose: a lambda field would break Activity's
    // equality and the registry's throttle depends on it.
    single { ActivityCommands(installs = get(), controller = get(), registry = get()) }
    // What the current view has selected. App-scoped so the surface can read it
    // without knowing which screen published it; the view clears it on the way out.
    single { SelectionRegistry() }
    // One-slot handoff: the launch driver parks "needs a code", the accounts module answers.
    single { TwoFactorLaunchGate() }
    single {
        val settingsService: ISettingsService = get()
        val words: HostWords = get()
        val windows: CompositionWindows = get()
        LaunchDriver(
            controller      = get(),
            notifications   = get(),
            indications     = get(),
            activities      = get(),
            showConsole     = { windows.show(LauncherConfigs.ConsoleComposition) },
            appScope        = get(),
            offlineProvider = get(),
            settingsService = settingsService,
            credentialStore = get(),
            twoFactorGate   = get(),
            stringsProvider = { words.strings(NexiraStrings.NAMESPACE) },
        )
    }
    // Surfaces app-scoped installs (PackInstallService) into the notification
    // center. createdAtStart so its collector is live before the first install
    // can fire; start() launches on the shared app scope.
    single(eager = true) {
        val words: HostWords = get()
        InstallDriver(
            service         = get(),
            notifications   = get(),
            appScope        = get(),
            stringsProvider = { words.strings(NexiraStrings.NAMESPACE) },
        ).also { it.start() }
    }
    // Feeds the self-identifying services (installs, updates, content) into the
    // activity registry. Launch and game entries come from LaunchDriver, which
    // is the only place that knows which pack a LaunchState belongs to.
    // createdAtStart for the same reason as InstallDriver: the collector must
    // be live before the first report can fire.
    single(eager = true) {
        ActivityDriver(
            registry   = get(),
            installs   = get<PackInstallService>().installs,
            updates    = get<PackUpdateStatusHub>().statuses,
            contentUpdates = get<InstanceContentUpdater>().runs,
            repository = get(),
            appScope   = get(),
        ).also { it.start() }
    }
    // What the screens of packs are made from, their composition root, which they read through a key.
    single {
        val host: Maker = this
        PackScreens { type -> host.get(type) }
    }
    // Surfaces pack-update outcomes (background auto-updater + manual flows via
    // the status hub) into the notification center. Same lifecycle rationale as
    // InstallDriver.
    single(eager = true) {
        val words: HostWords = get()
        PackUpdateDriver(
            hub             = get(),
            repository      = get(),
            notifications   = get(),
            nav             = get(),
            appScope        = get(),
            stringsProvider = { words.strings(NexiraStrings.NAMESPACE) },
        ).also { it.start() }
    }
}

/** The widgets the arrangement an older build saved at [file] names, none where there is no such file or it will not parse. */
internal fun olderLayoutIds(file: Path, json: Json): Set<String> {
    if (!Files.exists(file)) return emptySet()
    return runCatching { instanceIdsIn(json.parseToJsonElement(readUtf8(file))) }
        .onFailure { LoggerFactory.getLogger("WidgetStateGc").warn("Could not read the widgets of {}, their state is not kept", file, it) }
        .getOrDefault(emptySet())
}

/**
 * Every factory of the scope tree that could not make its key, told to [problems]:
 * a key a module brought as that module, by its own name in the person's language,
 * and one of the host's as the part of the host it belongs to.
 */
internal fun reportedTo(problems: CoreProblems, keys: HostKeys? = null): FactoryFailures =
    FactoryFailures { id, _, cause ->
        val owner = keys?.ownerOf(id)
        val problem = if (owner != null) {
            CoreProblem.ModuleMissing(owner.moduleId, owner.name(), cause)
        } else {
            CoreProblem.PartMissing(corePartOf(id), cause)
        }
        problems.report(problem)
    }

/**
 * The part of the core the key [id] stands for, which is what a person is told is
 * missing when the key cannot be made. The id itself goes to the log only.
 */
internal fun corePartOf(id: String): CorePart = CORE_PARTS[id] ?: CorePart.Other

private val CORE_PARTS: Map<String, CorePart> = buildMap {
    listOf(ConsoleKeys.Visible.id, ConsoleKeys.SetVisible.id).forEach { put(it, CorePart.Console) }
}

/**
 * The app's data registry as the launcher builds it, from the flows the services
 * behind each source hold. Apart from the module so a test builds the very same
 * registry from stand-in flows and checks every widget's needs against it.
 */
internal fun uiDataRegistry(
    activity: StateFlow<List<Activity>>,
    notifications: StateFlow<List<PersistedNotification>>,
    doNotDisturb: StateFlow<Boolean>,
    sslBypass: DataSource<Boolean>,
    background: StateFlow<BackgroundSettings>,
    restarts: StateFlow<InterfaceRestarts> = MutableStateFlow(InterfaceRestarts()),
): SourceRegistry = SourceRegistry().apply {
    register(ActivityKeys.Feed, flowSource(activity))
    register(NoticesKeys.History, flowSource(notifications))
    register(NoticesKeys.DoNotDisturb, flowSource(doNotDisturb))
    // What the window's owner provides when it opens the window: its state as the host reads it.
    declare(WindowKeys.State) { WindowState.Sample }
    declare(WindowKeys.Input) { WindowInputs() }
    declare(WindowKeys.Pointer) { null }
    // What the composition's backdrop publishes of what it shows.
    declare(BackdropKeys.Behind) { Backdrop.Page }
    // What the editor publishes while somebody arranges, and the centre region of where its pane is. No sample for
    // either: a sampled arrangement would say somebody arranges, and a sampled pane would hold the editor off nothing.
    declare(CompositionKeys.Arrangement)
    declare(CompositionKeys.ContentPane)
    register(NetKeys.SslBypass, sslBypass)
    register(BackgroundKeys.Settings, flowSource(background))
    register(InterfaceKeys.Restarts, flowSource(restarts))
    register(SystemKeys.RenderBackend, flowSource(RenderBackend.state))
    // What the main screen is, which only the host can ask the windowing system and only on its own thread.
    register(HostSystemKeys.Screen, flowSource(Screens.state))
    // One per page, so a profile page kept in the history comes back on the section
    // it was left on.
    // Every key here carries the sample the palette and the editor show a widget on
    // where no level of its kind is above: display data, never handed to a widget
    // drawn for use. How the launcher looks is the themes module's keys.
    registerFactory(ConsoleKeys.Visible, sample = { false }) { app ->
        val open = app.hostServices.get<CompositionWindows>().open
        val console = LauncherConfigs.ConsoleComposition
        flowSource(open.map { console in it }.stateIn(app.coroutineScope, SharingStarted.Eagerly, console in open.value))
    }
    registerFactory(AppWindowKeys.Open, sample = { emptySet() }) { app -> flowSource(app.hostServices.get<CompositionWindows>().open) }
    // The player whatever plays sound where the launcher runs answers, which every player widget reads and drives. A
    // gallery draws one on a player that is idle and does nothing.
    registerFactory(ConsoleKeys.Settings, sample = { ConsoleSettings() }) { app -> flowSource(app.hostServices.get<ConsoleSettingsStore>().settings) }
    registerFactory(NewsKeys.Channels) { app ->
        val host = app.hostServices
        flowSource(MutableStateFlow(hostNewsChannels(host.get(), host.get(), host.get(), host.get<UpstreamSite>().baseUrl)))
    }
    registerFactory(NoticesKeys.Board) { app -> flowSource(MutableStateFlow(app.hostServices.get<NotificationCenter>())) }
    registerFactory(NetKeys.CertificateQuestion, sample = { null }) { app ->
        val pending = app.hostServices.get<CertificateTrustGate>().pending
        flowSource(pending.map { it?.host }.stateIn(app.coroutineScope, SharingStarted.Eagerly, pending.value?.host))
    }
    registerFactory(Sources.PackScreens) { app -> flowSource(MutableStateFlow(app.hostServices.get<PackScreens>())) }
    registerFactory(ActivityKeys.Selection, sample = { null }) { app -> flowSource(app.hostServices.get<SelectionRegistry>().selection) }
    registerFactory(BackgroundKeys.Wallpaper, sample = { IdleWallpaperIntake }) { app -> flowSource(MutableStateFlow(app.hostServices.get<WallpaperIntake>())) }
    registerFactory(HostSystemKeys.Actions, sample = { NoHostActions }) { app -> flowSource(MutableStateFlow(app.hostServices.find<HostActions>() ?: NoHostActions)) }
    registerFactory(Sources.ScreenEffects) { app -> flowSource(MutableStateFlow(app.hostServices.get<WidgetModules>())) }
    registerFactory(PlaybackKeys.Player, sample = { IdlePlayer }) { app -> flowSource(MutableStateFlow(app.hostServices.get<MusicPlayerService>())) }
    // What the composition's owner provides around every surface it draws, with the
    // sample in the sense above: a composition of no document in particular.
    declare(CompositionKeys.Name) { SAMPLE_COMPOSITION }
    declare(CompositionKeys.Start) { SAMPLE_CONFIG }
    declare(CompositionKeys.Configs) { setOf(SAMPLE_CONFIG) }
    declare(CompositionKeys.Config) { SAMPLE_CONFIG }
    declare(CompositionKeys.Record) { Composition(start = SAMPLE_CONFIG, configs = mapOf(SAMPLE_CONFIG to Config())) }
    declare(CompositionKeys.Where) { emptySet() }
}

private val SAMPLE_COMPOSITION = CompositionName("sample")
private val SAMPLE_CONFIG = ConfigId("sample")

/**
 * The app's command registry as the launcher builds it, before a host adds what
 * only it can run. Apart from the module for the reason [uiDataRegistry] is.
 */
internal fun uiCommandRegistry(
    clearNotifications: () -> Unit,
    setDoNotDisturb: (Boolean) -> Unit,
    updateBackground: (BackgroundSettings.() -> BackgroundSettings) -> Unit,
    /** What takes the entries named out of the notification history. */
    dismissNotifications: (Set<PersistedNotification>) -> Unit = {},
    /** Where a link that passed the gate goes, the system's browser. */
    browse: (String) -> Unit = SystemActions::openUrl,
    /** What shows and hides the developer overlay, null on a build without one, which then answers nothing for it. */
    toggleDebugOverlay: (() -> Unit)? = null,
    /** The board the kernel's notices go on while the notices are the host's, none where nothing keeps them. */
    notices: Notices? = null,
): CommandRegistry = CommandRegistry().apply {
    notices?.let { board ->
        register(NoticeKeys.Post, command { notice -> board.post(notice) })
        register(NoticeKeys.Withdraw, command(board::dismiss))
    }
    register(NoticesKeys.ClearHistory, command { clearNotifications() })
    register(NoticesKeys.DismissHistory, command(dismissNotifications))
    register(NoticesKeys.SetDoNotDisturb, command(setDoNotDisturb))
    register(BackgroundKeys.Update, command(updateBackground))
    // What the system the launcher runs on does for any widget.
    // Gated here, where every opener passes, since a link can come from a third party's description or the network.
    register(SystemKeys.OpenUrl, command { url: String -> openInBrowser(url, browse) })
    register(SystemKeys.OpenFolder, command(SystemActions::openFolder))
    register(SystemKeys.OpenFile, command { path: String -> SystemActions.openFile(File(path)) })
    // Asked of whatever holds a clipboard, which is a module the assembly named rather than a branch per platform.
    // Where it named none there is nothing to copy to, and a copy is a command that did nothing, which is the answer
    // the interface already gives for every key nobody answers.
    //
    // Nothing about threads here, deliberately. The clipboard contract says its calls belong on the windowing
    // system's thread, and this is the code both platforms share, where there is no windowing system to name: the
    // one that has one hands over a clipboard already safe to call from anywhere.
    registerFactory(SystemKeys.CopyText) { app ->
        val clipboard = app.hostServices.find(Clipboard::class)
        command { text: String -> clipboard?.put(text) }
    }
    registerFactory(ConsoleKeys.SetVisible) { app ->
        val windows = app.hostServices.get<CompositionWindows>()
        val console = LauncherConfigs.ConsoleComposition
        command { visible -> if (visible) windows.show(console) else windows.close(console) }
    }
    registerFactory(ConsoleKeys.UpdateSettings) { app -> command(app.hostServices.get<ConsoleSettingsStore>()::update) }
    registerFactory(ActivityKeys.Perform) { app ->
        val activities = app.hostServices.get<ActivityCommands>()
        val registry = app.hostServices.get<ActivityRegistry>()
        command { request -> perform(request, registry, activities) }
    }
    registerFactory(NetKeys.TrustCertificate) { app ->
        val gate = app.hostServices.get<CertificateTrustGate>()
        command { until: Long -> gate.accept(Instant.ofEpochMilli(until)) }
    }
    registerFactory(NetKeys.DeclineCertificate) { app -> command { app.hostServices.get<CertificateTrustGate>().dismiss() } }
    registerFactory(AppWindowKeys.Show) { app -> command(app.hostServices.get<CompositionWindows>()::show) }
    registerFactory(AppWindowKeys.Close) { app -> command(app.hostServices.get<CompositionWindows>()::close) }
    toggleDebugOverlay?.let { toggle -> register(Commands.ToggleDebugOverlay, command { toggle() }) }
    // What the editor and the shell's regions publish while they are drawn.
    declare(ShellKeys.ToggleRightRail)
    // What each window provides of the commands it takes.
    declare(WindowKeys.Maximize)
    declare(WindowKeys.Minimize)
    declare(WindowKeys.Restore)
    declare(WindowKeys.Close)
    declare(WindowKeys.Frame)
    declare(WindowKeys.PickFiles)
}

/**
 * Whether the launcher's own server is reached past its certificate. The store
 * keeps every grant and answers per host, so its grants are read through the one
 * host the protocol names, and a grant expiring is heard on the next change to them,
 * the way the rail heard it before it read this.
 */
private fun sslBypassSource(store: SslBypassStore, host: String, scope: CoroutineScope): DataSource<Boolean> =
    flowSource(store.bypasses.map { store.isBypassed(host) }.stateIn(scope, SharingStarted.Eagerly, store.isBypassed(host)))

/** A module that brought keys: its id, and its name in the person's language as it is when asked. */
internal class ModuleOwner(val moduleId: String, val name: () -> String)

/**
 * The app's registries and the services modules declared, made together so a module's
 * keys are in before anything reads them, with who brought each key.
 *
 * Holds the app level's handle on the services once [appServices] was handed it, which
 * the launcher's services close with themselves.
 */
internal class HostKeys(
    val sources: SourceRegistry,
    val commands: CommandRegistry,
    val services: ContributedServices,
) {
    private var app: LevelServicesHost? = null

    private val owners = HashMap<String, ModuleOwner>()

    /** The key ids each jar module brought, by module id, and its contribution as it was when they were made. */
    internal val jars = HashMap<String, Pair<Set<String>, JarKeys>>()

    /** The module that brought the key [id], or null for one of the host's own. */
    @Synchronized
    fun ownerOf(id: String): ModuleOwner? = owners[id]

    @Synchronized
    internal fun own(ids: Set<String>, owner: ModuleOwner) = ids.forEach { owners[it] = owner }

    /** The app level's services, [app], kept for [moduleView] and [close]. */
    @Synchronized
    fun appServices(app: LevelServicesHost): LevelServicesHost = app.also { this.app = it }

    /** Closes the app level's services it was handed, with what the modules made for the app. */
    @Synchronized
    fun close() {
        app?.close()
        app = null
    }

    /** The app level's services as the module [moduleId] sees them, which is what its contributions are opened with. */
    @Synchronized
    fun moduleView(moduleId: String): LevelServices =
        services.viewOf(checkNotNull(app) { "the app level's services are not made yet" }, moduleId)

}

/**
 * The key contribution [contributionId] of the jar module [moduleId], whose name is
 * [name], as [current] answers it now: null once the module is switched off or gone,
 * another instance once the folder was read again.
 */
internal class JarKeys(
    val moduleId: String,
    val name: String,
    val contributionId: String,
    val current: () -> KeyContribution?,
)

/** The key contributions of every jar module [modules] has loaded, each followed as the modules change. */
internal fun jarKeysOf(modules: WidgetModules): List<JarKeys> =
    modules.state.value.of<KeyContribution>().map { loaded ->
        JarKeys(loaded.moduleId, loaded.moduleName, loaded.item.id) {
            modules.state.value.of<KeyContribution>().firstOrNull { it.moduleId == loaded.moduleId && it.item.id == loaded.item.id }?.item
        }
    }


/**
 * Registers into [keys] the keys of the modules the launcher brings in:
 *
 * - every module compiled into the build, out of [compiled], that [named] names. A
 *   module the document does not name brings no keys, which leaves a widget that
 *   needs one misplaced rather than drawn on nothing.
 * - every jar module in [jars], which are the ones switched on in the module list.
 *   Switching a jar on is how a person declares it, so it needs no name in the
 *   document as well.
 *
 * Both see the same of the host: what it offers every module alike, and nothing of its own graph.
 *
 * A name nothing here carries is logged and otherwise left alone, since its jar may
 * simply not be installed. A module whose keys cannot all be registered registers
 * none and is logged by name. One whose own code threw while declaring them is handed
 * to [onCrash], the way a module that crashed the interface is, which switches it off.
 *
 * [nameOf] answers a module's name, a key into its words, in the person's language,
 * for what is said about the module when one of its keys cannot be made.
 *
 * A jar's keys are registered at startup: one switched on later brings them at the
 * next start. One read again while the launcher runs answers them with its new code,
 * and one switched off leaves them missing, see [followModuleReloads].
 */
internal fun moduleKeys(
    keys: HostKeys,
    named: Set<String>,
    compiled: List<CompiledModule>,
    jars: List<JarKeys>,
    nameOf: (moduleId: String, key: String) -> String = { _, key -> key },
    onCrash: (moduleId: String, failure: Throwable) -> Unit = { _, _ -> },
) {
    val carried = compiled.map { it.id }.toSet() + jars.map { it.moduleId }
    (named - carried).forEach { moduleKeysLog.warn("The interface names the module '{}', which this launcher does not carry", it) }
    compiled.filter { it.id in named }.forEach { module -> compiledModuleKeys(keys, module, nameOf) }
    jars.forEach { jar ->
        val result = registerModuleKeys(jar.moduleId, jar.current, keys.sources, keys.commands, keys.services)
        settle(keys, jar.moduleId, ModuleOwner(jar.moduleId) { nameOf(jar.moduleId, jar.name) }, result) { cause -> onCrash(jar.moduleId, cause) }
        if (result is ModuleKeysResult.Registered) {
            synchronized(keys) { keys.jars[jar.moduleId + "/" + jar.contributionId] = result.ids to jar }
        }
    }
}

/**
 * Registers into [keys] the keys of the compiled [module], each key contribution on its own, and answers what came of each. The one way a compiled module's keys go in,
 * whether the document names it ([moduleKeys]) or it is brought in later ([HostBringIn]), so both go
 * through the same checks.
 */
internal fun compiledModuleKeys(
    keys: HostKeys,
    module: CompiledModule,
    nameOf: (moduleId: String, key: String) -> String,
): List<ModuleKeysResult> {
    val owner = ModuleOwner(module.id) { nameOf(module.id, module.name) }
    return module.contributions.filterIsInstance<KeyContribution>().map { contribution ->
        registerModuleKeys(module.id, contribution, keys.sources, keys.commands, keys.services).also { result ->
            settle(keys, module.id, owner, result) { /* a compiled module cannot be switched off */ }
        }
    }
}

private fun settle(keys: HostKeys, moduleId: String, owner: ModuleOwner, result: ModuleKeysResult, crashed: (Throwable) -> Unit) {
    when (result) {
        is ModuleKeysResult.Registered -> keys.own(result.ids, owner)
        is ModuleKeysResult.Refused -> {
            moduleKeysLog.error("Module '{}' brought no keys: {}", moduleId, result.reason, result.cause)
            result.cause?.let(crashed)
        }
    }
}

/**
 * Drops what [app]'s levels made from a jar module's keys whenever [modules] carry
 * another instance of its contribution, a reload or a switch off, so nothing goes on
 * running code of a class loader the module list is about to close. The next read
 * makes the key afresh from the module as it is then, or finds it missing.
 */
internal fun followModuleReloads(modules: StateFlow<WidgetModules.Snapshot>, keys: HostKeys, app: LevelScope, scope: CoroutineScope) {
    val followed = synchronized(keys) { keys.jars.values.toList() }
    if (followed.isEmpty()) return
    val seen = HashMap<String, KeyContribution?>()
    followed.forEach { (_, jar) -> seen[jar.moduleId + "/" + jar.contributionId] = jar.current() }
    scope.launch {
        modules.collect {
            followed.forEach { (ids, jar) ->
                val at = jar.moduleId + "/" + jar.contributionId
                val now = jar.current()
                if (now !== seen[at]) {
                    seen[at] = now
                    app.forgetMade(ids)
                }
            }
        }
    }
}

/**
 * Brings in what the jars of [modules] require of [compiled] as they change, a jar switched on while the
 * launcher runs say, so what it requires is there for what it contributes at once.
 */
internal fun followRequirements(modules: StateFlow<WidgetModules.Snapshot>, compiled: List<CompiledModule>, bringIn: BringIn, scope: CoroutineScope) {
    val graph = moduleGraph(compiled)
    scope.launch {
        modules.collect { now -> now.requires.mapNotNull(graph::providerOf).distinct().forEach { val _ = bringIn.bringIn(it) } }
    }
}

private val moduleKeysLog = LoggerFactory.getLogger("ModuleKeys")

/** That the presets' rail selections were carried into their rails, which the host does once at start. */
internal object RailLookCarriedOver
