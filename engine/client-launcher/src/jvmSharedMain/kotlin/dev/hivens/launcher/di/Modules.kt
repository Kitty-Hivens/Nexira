package dev.hivens.launcher.di

import dev.hivens.packs.api.InstanceFolders
import dev.hivens.app.information.api.AppInformation
import dev.hivens.auth.AccountStore
import dev.hivens.auth.AuthProvider
import dev.hivens.auth.CredentialsManager
import dev.hivens.auth.AuthProviderRegistry
import dev.hivens.libvault.SecretVault
import dev.hivens.auth.NameAuthProvider
import dev.hivens.auth.microsoft.MsaAuthProvider
import dev.hivens.auth.smartycraft.SmartyCraftAuthProvider
import dev.hivens.launch.ILauncherService
import dev.hivens.launch.LauncherService
import kotlinx.coroutines.flow.StateFlow
import dev.hivens.launch.LaunchState
import dev.hivens.launch.LaunchDefaultsNow
import dev.hivens.launch.LaunchStates
import dev.hivens.launch.api.LaunchDefaults
import dev.hivens.launcher.network.MsaConfig
import dev.hivens.launcher.network.MsaConfigLoader
import dev.hivens.launcher.network.UpstreamSite
import dev.hivens.auth.smartycraft.BridgeConfig
import dev.hivens.auth.smartycraft.BridgeConfigLoader
import dev.hivens.auth.smartycraft.SmartyCraftNews
import dev.hivens.auth.smartycraft.SmartyCraftAppearances
import dev.hivens.auth.smartycraft.SmartyCraftSite
import dev.hivens.auth.smartycraft.SmartyCraftSkinUpload
import dev.hivens.auth.smartycraft.SmartyCraftStandings
import dev.hivens.http.HttpClientProvider
import dev.hivens.transfer.KeptDownloads
import dev.hivens.transfer.TransferEngine
import dev.hivens.auth.AccountAppearances
import dev.hivens.auth.AppearancesByProvider
import dev.hivens.auth.SkinUploaders
import dev.hivens.auth.microsoft.MsaWardrobe
import dev.hivens.core.api.interfaces.ISettingsService
import dev.hivens.core.api.interfaces.*
import dev.hivens.packs.api.PackRepository
import dev.hivens.auth.ICredentialStore
import dev.hivens.launcher.*
import dev.hivens.launch.EarlyLoadingScreen
import dev.hivens.launch.EnvironmentPreparer
import dev.hivens.launch.AuthlibRedirect
import dev.hivens.launch.GameCommandBuilder
import dev.hivens.launch.InstanceWorkRegistry
import dev.hivens.launch.LauncherController
import dev.hivens.launch.RunningPackSource
import dev.hivens.launcher.mrpack.MrpackInstaller
import dev.hivens.launch.AgentExtractor
import dev.hivens.launch.ProfilerProfileStore
import dev.hivens.launcher.platform.PlatformPaths
import dev.hivens.launch.runtime.RuntimeProvisioner
import dev.hivens.launch.runtime.loader.LauncherLoaderSetups
import dev.hivens.launch.runtime.loader.LoaderRegistry
import dev.hivens.launch.runtime.loader.LoaderSetups
import dev.hivens.core.smrt.ModIconResolver
import dev.hivens.core.api.dto.modrinth.ModrinthProject
import dev.hivens.core.api.dto.modrinth.ModrinthSearchResponse
import dev.hivens.core.api.dto.modrinth.ModrinthVersion
import dev.hivens.cache.CacheConfig
import dev.hivens.cache.read
import dev.hivens.cache.StaleMode
import dev.hivens.core.data.NewsPage
import dev.hivens.core.data.ModuleId
import dev.hivens.clock.Clock
import dev.hivens.clock.SystemClock
import dev.hivens.launcher.cache.CacheFactory
import dev.hivens.launcher.PackImportService
import dev.hivens.launcher.PackInstallCoordinator
import dev.hivens.launcher.PackInstallService
import dev.hivens.launcher.PackOperationService
import dev.hivens.launcher.imports.LocalPackCreator
import dev.hivens.launcher.curseforge.CurseForgeZipInstaller
import dev.hivens.launcher.cache.ModrinthCaches
import dev.hivens.launcher.cache.ModIconCaches
import dev.hivens.launcher.cache.ModIconLookups
import kotlinx.serialization.builtins.serializer
import dev.hivens.launcher.cache.SmrtPackCaches
import dev.hivens.core.update.PackUpdater
import dev.hivens.core.update.PackUpdateStatusHub
import dev.hivens.launcher.instance.ContentInstaller
import dev.hivens.pack.scan.ContentScanCache
import dev.hivens.launcher.instance.InstalledIndex
import dev.hivens.launcher.instance.InstallTargets
import dev.hivens.pack.content.InstanceContentManager
import dev.hivens.pack.scan.InstanceContentScanner
import dev.hivens.launcher.instance.InstanceContentUpdater
import dev.hivens.launcher.instance.ModInstaller
import dev.hivens.launcher.instance.ModAdvisory
import dev.hivens.launcher.instance.InstanceSizeService
import dev.hivens.launcher.instance.PackInstanceService
import dev.hivens.launcher.news.CuratedNewsFeed
import dev.hivens.launcher.news.SyndicationNewsFeed
import dev.hivens.launcher.modrinth.ModrinthClient
import dev.hivens.launcher.smrt.SmrtPackClient
import dev.hivens.launcher.smrt.SmrtSyncService
import dev.hivens.pack.content.ModRoster
import dev.hivens.launcher.sources.FilePackArtMemory
import dev.hivens.launcher.sources.PackArtResolver
import dev.hivens.launcher.sources.RoutingPackUpdater
import dev.hivens.launcher.sources.SourceWorks
import dev.hivens.pack.apply.ApplyJournal
import dev.hivens.launcher.update.ApplyRecovery
import dev.hivens.launcher.update.PackAutoUpdateService
import dev.hivens.pack.apply.PackSnapshotService
import dev.hivens.launcher.update.PackUpdateService
import dev.hivens.pack.apply.SnapshotRollback
import io.ktor.client.*
import io.ktor.client.engine.okhttp.*
import io.ktor.client.plugins.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Protocol as HttpProtocol
import dev.hivens.services.Declarations
import dev.hivens.services.Maker
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.slf4j.LoggerFactory
import dev.hivens.launcher.SettingsService

/**
 * Concurrent requests OkHttp will run against one host. Matches the transfer engine's own ceiling, see the
 * dispatcher note there.
 */
private const val MAX_REQUESTS_PER_HOST = 8

private const val CONNECT_TIMEOUT_SECONDS = 30L
private const val READ_TIMEOUT_SECONDS = 300L

/**
 * What the launcher asks the network with: the one client, the downloader over it, and where the SmartyCraft bridge and Microsoft answer.
 */
fun Declarations.network() {

    single<Json> {
        Json {
            ignoreUnknownKeys = true
            prettyPrint = true
            isLenient = true
            encodeDefaults = true
            // Coerce unknown enum values to the field's default instead
            // of throwing. Without this, downgrading the launcher to a
            // build that does not yet declare a recently-added enum
            // variant (e.g. a ThemeMode written by a newer build, read
            // by an older one) blows up SettingsService.reload() and
            // SilentlyResetsEverything to defaults -- the user loses
            // every other setting because of one unknown value.
            coerceInputValues = true
        }
    }

    /**
     * The one HTTP client, under everything the launcher asks. Strict TLS, and nothing relaxes it for any host.
     */
    single<OkHttpClient> {
        OkHttpClient.Builder()
            .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            // HTTP/1.1 only. This client carries the pack downloads, which are
            // fetched one file at a time, so multiplexing buys nothing while h2's
            // framing adds a failure mode we have seen in the wild: a middlebox on
            // a filtered route resets the stream mid-body with PROTOCOL_ERROR and
            // the transfer dies. One request per connection has no stream to reset.
            .protocols(listOf(HttpProtocol.HTTP_1_1))
            // Raised in step with the transfer engine's permit ceiling. OkHttp allows
            // five requests per host by default, so a pool that grew past that would
            // queue inside the client, measure the extra permit as no gain, and hand
            // it straight back -- the engine would never be able to use what it asked
            // for. The engine, not this number, decides how many actually run.
            .dispatcher(Dispatcher().apply { maxRequestsPerHost = MAX_REQUESTS_PER_HOST })
            .build()
    }

    /** The same client for whoever makes OkHttp calls of its own, the picture loader. */
    single<Call.Factory> { get<OkHttpClient>() }

    // Redirects are left to Ktor here. OkHttp follows them on its own unless told
    // not to, https to plaintext http included, and Ktor's handling, which refuses
    // that downgrade, then never sees one. This client fetches whatever a pack
    // manifest names, so a redirect is one more address it did not choose. The
    // OkHttp client itself keeps following them for the pictures.
    single {
        val client = buildHttpClient(withoutOwnRedirects(get<OkHttpClient>()), get())
        HttpClientProvider { client }
    }

    /**
     * The one downloader. Every path that writes network bytes to disk goes
     * through it, so retry, resume, block-parallel transfer, verification and the
     * concurrency decision are the same wherever the bytes came from.
     */
    single { TransferEngine(get<HttpClientProvider>(), kept = get()) }

    /** What installs that did not finish had downloaded. Tidied once a run, off the thread that asks for it. */
    single {
        KeptDownloads(get<Path>().resolve("downloads").resolve("kept"))
            .also { get<CoroutineScope>().launch(Dispatchers.IO) { it.prune() } }
    }

    // ── The bridge ──────────────────────────────────────────────────────────
    // Everything about a SmartyCraft account is asked of the bridge, which speaks their protocol so
    // the launcher does not: no hash of their jar, no signature, no status string, and nothing about
    // the machine this runs on.
    //
    // Where it answers is read from <dataDir>/server-config.json where there is one, defaults where
    // there is not, and the nexira.conduit.baseurl property overrides the base for a second machine
    // or a staging one.
    single<BridgeConfig> {
        BridgeConfigLoader(get()).load(get<Path>())
    }

    // Which application Microsoft sign-in goes out as, the launcher's own unless the file or the environment says another.
    single<MsaConfig> {
        MsaConfigLoader(get()).load(get<Path>())
    }

    // Where a person reads, which is the site and not where the launcher asks.
    single { UpstreamSite(baseUrl = SmartyCraftSite.BASE) }
}

// ── App composition modules ─────────────────────────────────────────────────
// The engine's services in intent-named parts, so the auth and mirror pieces have
// clean seams and the inline assembly (LoaderRegistry, SmrtPackCaches, the
// dashboard cache) lives in named factories below. All are declared together, so
// which part a service is in does not affect resolution, only grouping.

/**
 * Auth + credential storage seam. The load-bearing target of the client-auth
 * extraction: the credential manager and the SmartyCraft auth provider.
 */
fun Declarations.auth() {
    single { CredentialsManager(get(), get(), get<SecretVault>()) }
    // Interface aliases for the launch-flow seam. LauncherController binds the
    // I* slices; other consumers keep the concrete type. get<Concrete>() reuses
    // the single instance rather than building a second.
    single<ICredentialStore> { get<CredentialsManager>() }
    single<AccountStore> { get<CredentialsManager>() }

    // One instance: it holds the session cache and the pending second-factor state, and a second one
    // would not know of a code completed through the first.
    single { SmartyCraftStandings() }
    single<AuthProvider> {
        SmartyCraftAuthProvider(get<HttpClientProvider>(), get<BridgeConfig>(), registerUrl = SmartyCraftSite.REGISTER, standings = get())
    }

    // The Microsoft provider + the registry the content
    // router and launch gate consult. Microsoft is always constructible but only
    // JOINS the registry -- and so surfaces in the login UI and activates its
    // launch gate -- when a client id is configured.
    single { MsaAuthProvider(get<HttpClientProvider>(), get<MsaConfig>().clientId) }

    // How the accounts look and what dresses them, each asked of the service that holds the account.
    single { get<AccountStore>().let { kept -> MsaWardrobe(get<HttpClientProvider>()) { uuid -> kept.loadSession(MsaAuthProvider.PROVIDER_KEY, uuid) } } }
    single<AccountAppearances> {
        AppearancesByProvider(
            mapOf(
                get<AuthProvider>().id to SmartyCraftAppearances(get<HttpClientProvider>(), get<BridgeConfig>()),
                MsaAuthProvider.PROVIDER_KEY to get<MsaWardrobe>(),
            ),
        )
    }
    single {
        SkinUploaders(
            mapOf(
                get<AuthProvider>().id to SmartyCraftSkinUpload(get<HttpClientProvider>(), get<BridgeConfig>()),
                MsaAuthProvider.PROVIDER_KEY to get<MsaWardrobe>(),
            ),
        )
    }
    single {
        AuthProviderRegistry(
            buildList {
                add(get<AuthProvider>())
                find<NameAuthProvider>()?.let(::add)
                if (get<MsaConfig>().enabled) add(get<MsaAuthProvider>())
            },
        )
    }
}

/**
 * Cross-cutting disk cache layer (TTL + stale-while-revalidate). CacheFactory
 * shares the app Json, the process-lifetime IO scope, and a system clock; the
 * per-endpoint pack-metadata namespaces live in the [SmrtPackCaches.from] factory.
 */
fun Declarations.cache() {
    single<Clock> { SystemClock }
    single { CacheFactory(rootDir = get<Path>().resolve("cache"), json = get(), scope = get(), clock = get()) }
    // Content-scan cache (Xodus-backed) + the scanner that reads it, so re-opening a
    // pack's Content tab reads parsed mod metadata from the DB instead of re-cracking
    // every jar. Keyed by canonical path, validated by size+mtime.
    single {
        val caches: CacheFactory = get()
        ContentScanCache({ caches.environment() }, "content-scan", get())
    }
    // The scanner bounds icons through the raster codec it finds itself, and an assembly without one keeps them as they are.
    single { InstanceContentScanner(get()) }
    single { SmrtPackCaches.from(get()) }
    single { modrinthCaches() }
}

/**
 * Hivens mirror: pack client + sync, the Smarty -> open-smrt interop swap, the
 * SC-bound authlib swap, the pack installers, and the per-mod icon resolver.
 */
fun Declarations.mirror() {
    // Hivens Mirror sync. Always wired so toggling on at runtime requires no graph rebuild.
    single { SmrtPackClient(get<HttpClientProvider>(), caches = get()) }
    single<IMirrorPackClient> { get<SmrtPackClient>() }
    single { ModrinthClient(get<HttpClientProvider>(), get(), caches = get()) }
    // Per-file updates for an instance's own folders: checks Modrinth by hash and
    // swaps jars in place. App-scoped, so a batch of forty survives leaving the tab
    // that started it.
    single { InstanceContentUpdater(modrinth = get(), manager = InstanceContentManager(), scope = get(), work = get()) }
    // What an instance holds by catalogue project, over the file-hash cache the
    // icon lookups keep, so a folder that has not changed is not hashed again.
    single { InstalledIndex(scanner = get(), modrinth = get(), hashOf = get<ModIconLookups>()::sha1) }
    // Installing a mod means installing what it cannot run without: the browser
    // used to fetch the one jar that was clicked and leave the player to meet the
    // missing dependency on the loading screen.
    single { ContentInstaller(modrinth = get(), index = get(), manager = InstanceContentManager(), work = get(), running = get()) }
    single { ModInstaller(core = get(), index = get(), repository = get(), dataDir = get()) }
    // Which packs a project found outside any pack could go into, for the install that asks.
    single { InstallTargets(modrinth = get(), index = get(), repository = get(), dataDir = get()) }
    single { SmrtSyncService(get(), get(), get()) }

    // What a source lists, a pack's page and its builds are the source modules' own,
    // which the catalogue module takes as contributions. Nothing here lists them.

    // What each source does to the packs it installs, by the id the records carry: the
    // source modules bring it, and the host hands it in once they are taken. Until then
    // every source is missing.
    single { SourceWorks() }

    // Resolves an installed instance's native cover from its source when the
    // install didn't capture one (pre-field instances), so Library cards and the
    // PackDetail hero show real art instead of the pixel placeholder.
    single {
        PackArtResolver(
            sources = get(),
            memory  = FilePackArtMemory(get<Path>().resolve("cache").resolve("pack-art.json"), get()),
        )
    }

    // Install write side: hands a (pack, version) to the installer of the source it
    // came from.
    single { PackInstallCoordinator(sources = get()) }
    // App-scoped owner of catalogue installs: runs the install on the shared
    // process scope (get<CoroutineScope>()) so navigating away from Browse does
    // not cancel a download mid-flight.
    single { PackInstallService(runInstall = get<PackInstallCoordinator>()::install, scope = get(), kept = get()) }
    single {
        CurseForgeZipInstaller(
            json = get(),
            javaManager = get(),
            runtimeProvisioner = get(),
            repository = get(),
            dataDir = get(),
        )
    }
    single { PackImportService(mrpackInstaller = get(), cfInstaller = get()) }
    // Create an empty local pack from scratch (name + MC + loader); the Content
    // tab's Modrinth browser + local-jar add fill it in.
    single { LocalPackCreator(runtimeProvisioner = get(), javaManager = get(), repository = get(), dataDir = get()) }

    single<IPackSyncService> { get<SmrtSyncService>() }

    // SC-bound pack authlib swap: the patched jar is pulled from the SC client distribution, the same
    // source the pack's own sync reads.
    single { PackInstaller(syncService = get(), runtimeProvisioner = get(), repository = get(), dataDir = get()) }
    // Instance-level mutations that reach past the registry (full delete, detach,
    // reattach). A detach keeps the cover the resolver already knows, and a reattach
    // goes back through the updater of the source the pack was detached from.
    single {
        val art: PackArtResolver = get()
        PackInstanceService(
            repository = get(),
            dataDir = get(),
            running = get(),
            work = get(),
            snapshots = get(),
            journal = get(),
            sizes = get(),
            knownArt = art::cached,
            sources = get(),
        )
    }
    // On-disk size of an instance, measured on the app scope and shared, so a
    // surface that asks again does not re-walk a tree the size of a world save.
    single { InstanceSizeService(dataDir = get(), scope = get(), clock = get()) }
    // App-scoped owner of the operations that rewrite an installed instance
    // (an update apply, a repair): one per instance, outliving the surface that
    // started it -- see PackOperationService.
    single { PackOperationService(scope = get(), sizes = get(), work = get()) }
    // Update write side: moves an installed mirror instance to another build
    // (forward update or version switch) via the reconcile engine. Concrete
    // SmrtPackClient for the summary/version-list poll the interface slice lacks.
    single { PackSnapshotService(dataDir = get(), json = get()) }
    // What each instance is busy with, for the launch controls and the controller
    // that must not start a game over files being rewritten.
    single { InstanceWorkRegistry() }
    single { ApplyJournal(dataDir = get(), json = get()) }
    // Startup rollback for updates a hard crash interrupted (journal + snapshot).
    single { ApplyRecovery(snapshotService = get(), repository = get(), journal = get(), dataDir = get(), work = get()) }
    single {
        val settings = get<ISettingsService>()
        val reading = find<ReadingLanguage>()
        PackUpdateService(
            client = get<SmrtPackClient>(),
            syncService = get(),
            repository = get(),
            snapshotService = get(),
            journal = get(),
            dataDir = get(),
            roster = get(),
            languages = { reading?.tags() ?: listOf(settings.getSettings().locale) },
        )
    }
    // One PackUpdater above, routing to the updater of the source each instance came
    // from. The UI injects the interface and knows nothing of the split, which is the
    // point, since the alternative was every caller testing the origin itself. A pack
    // whose source cannot be asked keeps its snapshots, rolled back with nothing from it.
    single<PackUpdater> { RoutingPackUpdater(sources = get(), snapshots = SnapshotRollback(get(), get(), get())) }
    // What a pack may have in `mods/`: one rule for the sync, the launch and a reattach, whatever the source.
    single { ModRoster() }
    // Background auto-updater over installed mirror instances. Reads the current
    // auto-update policy each pass via the settings service. Also bound as the
    // status hub so UI badges and manual flows share one state.
    single {
        val settings = get<ISettingsService>()
        val running = get<RunningPackSource>()
        PackAutoUpdateService(
            repository = get(),
            updater = get<PackUpdater>(),
            settingsProvider = { settings.getSettings() },
            work = get(),
            runningPackId = { running.runningPackInstanceId.value },
        )
    }
    single<PackUpdateStatusHub> { get<PackAutoUpdateService>() }
    single {
        MrpackInstaller(
            transfers = get(),
            json = get(),
            javaManager = get(),
            runtimeProvisioner = get(),
            repository = get(),
            dataDir = get(),
        )
    }

    // Per-mod icon URL resolver for the Library PackDetail Content tab.
    // Direct iconUrl wins; otherwise resolves a Modrinth project's icon
    // via ModrinthClient. Results cached per project_id inside the
    // resolver instance.
    single {
        val client: ModrinthClient = get()
        ModIconLookups(
            caches        = modIconCaches(),
            versionByHash = { sha1 -> client.versionByHash(sha1) },
            projectIcon   = { projectId -> client.resolveProject(projectId).iconUrl },
        )
    }
    single {
        val lookups: ModIconLookups = get()
        ModIconResolver(
            resolveProjectIcon = lookups::iconForProject,
            resolveIconByHash  = lookups::iconForHash,
            hashFile           = lookups::sha1,
        )
    }
}

/**
 * Runtime provisioning + JVM command assembly: managed Java, natives + classpath
 * + command building, loader resolution (the [loaderRegistry] factory), vanilla /
 * loader library provisioning, and the adaptive-heap profiler.
 */
fun Declarations.runtime() {
    single { EnvironmentPreparer() }
    single {
        // Where the game sends what it asks at every join. The bridge carries those three pages, which
        // is what makes joining work for somebody whose provider does not route to the server at all.
        val bridge = get<BridgeConfig>()
        GameCommandBuilder(AuthlibRedirect(launcherUrl = "${bridge.baseUrl}/launcher/", sessionHost = bridge.host))
    }

    // Canonical runtime provisioner -- vanilla + loader libraries from the
    // official Mojang/Forge CDNs into the shared roots.
    //
    // Which loader installs a pack's runtime is answered by the modules: the launch takes every loader they
    // bring and the host attaches the shelf of them here once they are up. The registry starts empty, so a
    // launcher assembled without the launch says plainly that it cannot install a loader.
    single { LoaderRegistry() }
    // What each loader is opened with, a runner only where this host can start a process: without one,
    // Forge from 1.13 and NeoForge say so instead of installing.
    single<LoaderSetups> {
        LauncherLoaderSetups(
            clientProvider = get(),
            transfers = get(),
            json = get(),
            root = get<Path>().resolve("loader-cache"),
            installer = find(),
        )
    }
    single {
        RuntimeProvisioner(
            librariesDir = get<PlatformPaths>().librariesDir,
            assetsDir = get<PlatformPaths>().assetsDir,
            clientProvider = get(),
            transfers = get(),
            json = get(),
            loaderRegistry = get(),
            // Only a host whose C library cannot load Mojang's natives binds one
            hostNatives = find(),
        )
    }

    // Adaptive-memory profiler: reads the agent's per-session metrics + persists
    // the per-instance derived-heap profile; extracts the agent jar to the data dir.
    single { ProfilerProfileStore(get()) }
    single { AgentExtractor(get<Path>()) }
}

/**
 * The launch flow: the orchestrator [LauncherController] and the
 * [ILauncherService] that spawns the process.
 */
fun Declarations.launchPipeline() {
    /**
     * Launch-flow orchestrator. Consumes client-core interfaces and the shared
     * coroutine scope; no UI types (i18n strings, console service) leak in.
     */
    single {
        LauncherController(
            authService          = get(),
            authProviderRegistry = get(),
            credentialsManager   = get(),
            settingsService      = get(),
            launcherService      = get(),
            packRepository       = get(),
            smrtPackClient       = get(),
            smrtSyncService      = get(),
            roster               = get(),
            dataDirectory        = get(),
            appScope             = get(),
            work                 = get(),
            // The launch module's own, found where one is brought in and at every launch, since it can be loaded again.
            launchDefaults       = { find<LaunchDefaultsNow>()?.invoke() ?: LaunchDefaults() },
        )
    }

    // The slice the settings surfaces consume, so they do not pull the whole
    // orchestrator in to ask one question. Same instance, not a second one.
    single<RunningPackSource> { get<LauncherController>() }

    /**
     * Basic launch service. All collaborators are constructor-injected so the
     * facade is fully replaceable / mockable in tests.
     */
    // Where the launch stands, as the launch module's key reads it: one member over the controller.
    single<LaunchStates> {
        val controller = get<LauncherController>()
        object : LaunchStates {
            override val states: StateFlow<LaunchState> get() = controller.state
        }
    }

    single<ILauncherService> {
        LauncherService(
            host               = get(),
            envPreparer        = get(),
            commandBuilder     = get(),
            runtimeProvisioner = get(),
            profilerStore      = get(),
            agentExtractor     = get(),
            // Whoever reads the mods writes the line about what they are missing. The launch does not.
            sharedAssetsDir    = get<PlatformPaths>().assetsDir,
            sharedLibrariesDir = get<PlatformPaths>().librariesDir,
            advisory           = ModAdvisory(get()),
        )
    }
}

/**
 * Core platform + persistence remainder: paths, settings, the shared coroutine
 * scope and its lifecycle hooks, crash reporting, and the server-list / pack /
 * layout-graph repositories -- the pieces every other module sits on.
 */
fun Declarations.app(scope: CoroutineScope) {
    single<ISettingsService> {
        val dataDir: Path = get()
        SettingsService(get(), dataDir.resolve(SettingsService.FILE))
    }

    /**
     * [scope], made by [appScope]: the process-lifetime coroutine scope for fire-and-forget background
     * work (tray-launch flow, AutoSync, `LauncherController.launch`).
     * SupervisorJob so a single failed child doesn't take down the
     * rest. Single shared scope across the whole launcher so the JVM
     * shutdown hook installed by [AppCoroutineScopeHook] cancels every
     * coroutine on process exit.
     *
     * The handler is not optional. SupervisorJob isolates siblings from a
     * failed child; it does not consume the throwable. Without a handler the
     * failure reaches `Thread.getDefaultUncaughtExceptionHandler`, which this
     * launcher wires to the crash reporter plus a modal "Nexira quit
     * unexpectedly" dialog -- shown on the EDT, i.e. the one thread Compose
     * draws on. A background pack-update push that throws would freeze the
     * window behind a report of a crash that did not happen, and invite the
     * user to file it. Fire-and-forget work failing is a log line.
     */
    single<CoroutineScope> { scope }

    // Puts back any fml.toml a session left changed because the launcher closed
    // before its game did. Once per start, off the boot path.
    single(eager = true) {
        val instances = InstanceFolders.under(get<Path>())
        EarlyScreenRestore(
            get<CoroutineScope>().launch {
                val n = EarlyLoadingScreen.restoreAll(instances)
                if (n > 0) LoggerFactory.getLogger("EarlyLoadingScreen").info("Put back fml.toml in {} instance(s)", n)
            },
        )
    }

    // The news archive, read from the site's paginated index rather than from the
    // dashboard payload -- which carries three entries and is why a widget asked
    // for twenty showed three. The dashboard stays the floor when the site cannot be read.
    // The news, a page at a time, read by the bridge off whichever of their two sources answers.
    // The launcher used to fetch a page of their site and scan its markup for this, which a player
    // whose provider does not route to them could never do at all.
    // Declared here rather than beside the channels, because a page is kept between reads and the
    // cache factory lives at this level: the channel graph on its own has none, and the test that
    // resolves every binding in it is what said so.
    single { SmartyCraftNews(get<HttpClientProvider>(), get<BridgeConfig>(), newsCache()) }
    single<INewsFeed> { get<SmartyCraftNews>() }

    // The second channel: any RSS or Atom address the user names, or nothing at
    // all while the field is empty -- no default feed ships and no request is made
    // for this until one is set. Registered under its own concrete type rather
    // than as a second INewsFeed so nothing resolves it by accident: a surface
    // asking for "the news feed" still gets the launcher's own.
    // The channel that needs nothing configured: a pool of lines bundled with the
    // launcher, overridable at <dataDir>/news-curated.txt so it can grow without a
    // rebuild. No request, ever.
    single { CuratedNewsFeed(dataDir = get()) }

    single {
        val settings: ISettingsService = get()
        SyndicationNewsFeed(
            clientProvider = get<HttpClientProvider>(),
            url = { settings.getSettings().altNewsFeedUrl },
            cache = altNewsCache(),
        )
    }

    // The records of installed packs, kept by whichever store the assembly brings.
    single<PackRepository> { PackRepository.found }

}

/**
 * The process-lifetime coroutine scope for fire-and-forget background work, made by the host before its services so
 * the app level's services run under it too. See [app].
 *
 * The handler is not optional: SupervisorJob isolates siblings from a failed child, it does not consume the throwable,
 * and a failure reaching the default uncaught-exception handler would put the crash dialog over a window whose job
 * merely failed.
 */
fun appScope(): CoroutineScope {
    val log = LoggerFactory.getLogger("AppScope")
    return CoroutineScope(
        SupervisorJob() + Dispatchers.IO +
            CoroutineExceptionHandler { context, throwable ->
                log.error("background job failed in {}", context[CoroutineName]?.name ?: "app scope", throwable)
            },
    )
}

/** The restore of the loading screens a session left changed, started once a run. */
class EarlyScreenRestore(val job: Job)

// ── Module factories ────────────────────────────────────────────────────────

/**
 * Modrinth metadata caches, with the two kinds told apart.
 *
 * A PUBLISHED VERSION is immutable: its id names one set of files and those files
 * never change, so it is cached for a month and asked for again only when it falls
 * out. The catalogue's own launcher says the same thing about the same records and
 * keeps them effectively forever.
 *
 * A PROJECT is not. Its download count, its updated date and its description are
 * read as current, and this used to hand back an hour-old entry and then anything
 * up to a week old while a refresh ran behind it. A caller reads once, so the week
 * old numbers were what the page showed for the whole visit: a mod with two
 * hundred million downloads reported zero, because the entry predated the field.
 * Thirty minutes is the catalogue launcher's own figure for the same record. The
 * long window stays as a fallback for a machine with no network, which is the one
 * case where an old answer beats no answer.
 */
private fun Maker.modrinthCaches(): ModrinthCaches {
    val f: CacheFactory = get()
    val min = 60_000L
    val hour = 60 * min
    val day = 24 * hour
    return ModrinthCaches(
        project = f.create(
            "modrinth-project",
            ModrinthProject.serializer(),
            CacheConfig(ttlMs = 30 * min, staleTtlMs = 7 * day, staleMode = StaleMode.FallbackOnFailure),
        ),
        version = f.create(
            "modrinth-version",
            ModrinthVersion.serializer(),
            CacheConfig(ttlMs = 30 * day, staleTtlMs = 90 * day),
        ),
        // A page is current for minutes: counts and order move, and a search the
        // reader repeats later should see that. Within them it is the same page,
        // and offline the last one beats an error.
        search = f.create(
            "modrinth-search",
            ModrinthSearchResponse.serializer(),
            CacheConfig(ttlMs = 5 * min, staleTtlMs = day, staleMode = StaleMode.FallbackOnFailure, maxEntries = 128),
            // A page per query, filter set and offset: never served past the day, and
            // gone from disk after it.
            maxDiskAgeMs = day,
        ),
    )
}

/**
 * Mod icon namespaces, kept on disk so a launch asks the network only about what
 * is new. A hash names one published file forever and a file is itself for as long
 * as its path, size and time are, so both are kept for a year. A project's icon can
 * change, so it is kept for a week and the old one is shown while it is asked again.
 */
private fun Maker.modIconCaches(): ModIconCaches {
    val f: CacheFactory = get()
    val day = 24 * 60 * 60_000L
    return ModIconCaches(
        byHash = f.create("mod-icon-by-hash", String.serializer(), CacheConfig(ttlMs = 7 * day, maxEntries = 2048)),
        byProject = f.create("mod-icon-by-project", String.serializer(), CacheConfig(ttlMs = 7 * day, maxEntries = 2048)),
        fileHash = f.create("file-sha1", String.serializer(), CacheConfig(ttlMs = 365 * day, maxEntries = 4096)),
    )
}

/**
 * In-memory news-page cache (single-flight + 10-min SWR), keyed by page number.
 * Scrolling back up a rail, or reopening it, reads what was already fetched
 * instead of asking upstream for a page it just had; a page that came back empty
 * is not stored, so a failed read retries rather than sticking.
 */
private fun Maker.newsCache() =
    get<CacheFactory>().createInMemory<NewsPage>(
        "news",
        CacheConfig(
            ttlMs = 10 * 60_000L,
            staleTtlMs = Long.MAX_VALUE,
            maxEntries = 64,
            shouldStore = { it.items.isNotEmpty() },
        ),
    )

/**
 * The alternate channel's own cache, under its own name: the key inside is the
 * feed address, and two channels sharing one namespace would be one channel
 * answering for the other. Fewer entries because there is one document per
 * address rather than a page per scroll.
 */
private fun Maker.altNewsCache() =
    get<CacheFactory>().createInMemory<NewsPage>(
        "news-alt",
        CacheConfig(
            ttlMs = 10 * 60_000L,
            staleTtlMs = Long.MAX_VALUE,
            maxEntries = 8,
            shouldStore = { it.items.isNotEmpty() },
        ),
    )

// ── Helpers ───────────────────────────────────────────────────────────────────

/**
 * [client] with OkHttp's own redirect following off, so the Ktor client built on
 * it handles redirects itself. Shares [client]'s pool and dispatcher.
 */
internal fun withoutOwnRedirects(client: OkHttpClient): OkHttpClient =
    client.newBuilder().followRedirects(false).followSslRedirects(false).build()

/** Wraps the given [OkHttpClient] in a Ktor [HttpClient] with our shared timeouts, headers, and JSON content-negotiation. */
private fun buildHttpClient(okHttpInstance: OkHttpClient, json: Json): HttpClient =
    HttpClient(OkHttp) {
        engine { preconfigured = okHttpInstance }

        install(ContentNegotiation) { json(json) }

        install(HttpTimeout) {
            requestTimeoutMillis = 600_000
            connectTimeoutMillis = 30_000
            socketTimeoutMillis  = 600_000
        }

        defaultRequest {
            // This launcher, under its own name. Presenting itself as somebody else's launcher was
            // part of their sign-in ritual, and that ritual is the bridge's now.
            header("User-Agent", "Nexira/${AppInformation.found.version}")
            contentType(ContentType.Application.Json)
        }
    }
