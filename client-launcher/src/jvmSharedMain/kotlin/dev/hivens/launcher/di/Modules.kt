package dev.hivens.launcher.di

import dev.hivens.config.Protocol
import dev.hivens.config.Storage
import dev.hivens.auth.AccountStore
import dev.hivens.auth.AuthProvider
import dev.hivens.auth.CredentialsManager
import dev.hivens.auth.LegacyCredentialsManager
import dev.hivens.auth.AuthProviderRegistry
import dev.hivens.auth.IKeyringStorage
import dev.hivens.libvault.SecretVault
import dev.hivens.auth.OfflineAuthProvider
import dev.hivens.auth.microsoft.MsaAuthProvider
import dev.hivens.auth.smartycraft.SmartyCraftAuthProvider
import dev.hivens.launch.ILauncherService
import dev.hivens.launch.LauncherService
import kotlinx.coroutines.flow.StateFlow
import dev.hivens.launch.LaunchState
import dev.hivens.launch.LaunchStates
import dev.hivens.launcher.network.CertificateTrustGate
import dev.hivens.launcher.network.CertificateTrustInterceptor
import dev.hivens.launcher.network.JsonSslBypassStore
import dev.hivens.launcher.network.MsaConfig
import dev.hivens.launcher.network.MsaConfigLoader
import dev.hivens.launcher.network.ServerProtocolConfig
import dev.hivens.launcher.network.ServerProtocolConfigLoader
import dev.hivens.launcher.protocol.LauncherHashCache
import dev.hivens.launcher.protocol.SmartycraftV1Protocol
import dev.hivens.http.HttpClientProvider
import dev.hivens.transfer.KeptDownloads
import dev.hivens.transfer.TransferEngine
import dev.hivens.core.api.SkinRepository
import dev.hivens.core.api.interfaces.ISettingsService
import dev.hivens.core.api.interfaces.*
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
import dev.hivens.launch.runtime.loader.CleanroomResolver
import dev.hivens.launch.runtime.loader.FabricLikeResolver
import dev.hivens.launch.runtime.loader.LiteLoaderResolver
import dev.hivens.launch.runtime.loader.ForgeLegacyResolver
import dev.hivens.launch.runtime.loader.Lwjgl3ifyResolver
import dev.hivens.launch.runtime.loader.ForgeResolver
import dev.hivens.launch.runtime.loader.LoaderRegistry
import dev.hivens.launch.runtime.loader.InstallerRunner
import dev.hivens.launch.runtime.loader.ModernInstallerResolver
import dev.hivens.core.smrt.ModIconResolver
import dev.hivens.core.api.dto.modrinth.ModrinthProject
import dev.hivens.core.api.dto.modrinth.ModrinthSearchResponse
import dev.hivens.core.api.dto.modrinth.ModrinthVersion
import dev.hivens.core.api.dto.smrt.SmrtCommunityPack
import dev.hivens.core.api.dto.smrt.SmrtPackListing
import dev.hivens.core.api.dto.smrt.SmrtPackManifest
import dev.hivens.core.api.dto.smrt.SmrtPackSummary
import dev.hivens.cache.CacheConfig
import dev.hivens.cache.read
import dev.hivens.cache.StaleMode
import dev.hivens.core.data.NewsItem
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
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import dev.hivens.core.api.dto.smrt.SmrtManifestVersions
import dev.hivens.launcher.cache.SmrtPackCaches
import dev.hivens.core.io.IconProcessor
import dev.hivens.core.security.SslBypassStore
import dev.hivens.core.update.PackUpdater
import dev.hivens.core.update.PackUpdateStatusHub
import dev.hivens.launcher.instance.ContentInstaller
import dev.hivens.launcher.instance.ContentScanCache
import dev.hivens.launcher.instance.InstalledIndex
import dev.hivens.launcher.instance.InstallTargets
import dev.hivens.launcher.instance.InstanceContentManager
import dev.hivens.launcher.instance.InstanceContentScanner
import dev.hivens.launcher.instance.InstanceContentUpdater
import dev.hivens.launcher.instance.ModInstaller
import dev.hivens.launcher.instance.ModAdvisory
import dev.hivens.launcher.instance.InstanceSizeService
import dev.hivens.launcher.instance.PackInstanceService
import dev.hivens.launcher.news.CuratedNewsFeed
import dev.hivens.launcher.news.SmartyCraftNewsFeed
import dev.hivens.launcher.news.toNewsItem
import dev.hivens.launcher.news.SyndicationNewsFeed
import dev.hivens.launcher.modrinth.ModrinthClient
import dev.hivens.launcher.smrt.SmrtPackClient
import dev.hivens.launcher.smrt.SmrtSyncService
import dev.hivens.launcher.smrt.ModStraySweep
import dev.hivens.launcher.smrt.SyncStraySweep
import dev.hivens.launcher.sources.FilePackArtMemory
import dev.hivens.launcher.sources.PackArtResolver
import dev.hivens.launcher.sources.RoutingPackUpdater
import dev.hivens.launcher.sources.SourceWorks
import dev.hivens.launcher.update.ApplyJournal
import dev.hivens.launcher.update.ApplyRecovery
import dev.hivens.launcher.update.PackAutoUpdateService
import dev.hivens.launcher.update.PackSnapshotService
import dev.hivens.launcher.update.PackUpdateService
import dev.hivens.launcher.update.SnapshotRollback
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
import java.net.Socket
import java.nio.file.Path
import java.security.KeyStore
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManager
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509ExtendedTrustManager
import javax.net.ssl.X509TrustManager
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.slf4j.LoggerFactory

/**
 * Concurrent requests OkHttp will run against one host on the direct channel.
 * Matches the transfer engine's own ceiling; see the dispatcher note there.
 */
private const val MAX_REQUESTS_PER_HOST = 8

/**
 * Network interaction: the two channels, the clients on them, the downloader and the protocol of the SmartyCraft host.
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
     * The hosts the user has agreed to reach on a refused certificate. Reads its
     * file when it is built, so no caller can be handed one that has not loaded
     * yet -- the ordering the bootstrap used to keep by hand, by initializing a
     * global before anything could resolve a client.
     */
    single<SslBypassStore> { JsonSslBypassStore(get<Path>().resolve("ssl-bypasses.json")) }

    /**
     * Where a refused certificate is parked for the shell to ask about. Held here
     * rather than in the UI module because the transport is what discovers the
     * refusal, and the launcher must not depend on the shell to report it.
     */
    single { CertificateTrustGate(get()) }

    // ── Smartycraft channel ───────────────────────────────────────────────────
    // Everything on `*.smartycraft.ru`. See the routing taxonomy in
    // [HttpClientProvider]'s KDoc.

    /**
     * Smartycraft bypass client. Backs the explicit "connect anyway" user
     * flow by being what the default [HttpClientProvider] and the Coil
     * [Call.Factory] below hand out once a grant exists, so a caller that has
     * just granted a bypass stays on the regular `authService` and reaches this
     * transport on its next request. Only the registrations below, and the
     * tests of this graph, ask for it by name.
     *
     * It is NOT a trust-nothing client: see [buildBypassScopedSsl]. Skipping
     * verification is scoped to a host the user granted, so this client
     * validates every other host exactly as the direct one does.
     */
    single {
        val cfg: ServerProtocolConfig = get()
        val bypasses: SslBypassStore = get()
        val (socketFactory, trustManager) = buildBypassScopedSsl(bypasses)

        BypassHttp(
            OkHttpClient.Builder()
                .connectTimeout(cfg.connectTimeoutMs, TimeUnit.MILLISECONDS)
                .readTimeout(cfg.readTimeoutMs, TimeUnit.MILLISECONDS)
                .sslSocketFactory(socketFactory, trustManager)
                .hostnameVerifier(bypassScopedHostnameVerifier(bypasses))
                .build(),
        )
    }

    // ── Direct channel ────────────────────────────────────────────────────────
    // Strict TLS, no per-host exceptions. Carries every outbound call the
    // launcher makes apart from the SSL-bypass escape hatch above.

    /**
     * Direct-channel client. Backs both the default [HttpClientProvider] and
     * the [DirectChannel].
     *
     * SSL bypass is intentionally not honored here: the third-party CDNs
     * we hit on this channel have rock-solid TLS, and silently widening the
     * bypass to them just because the user accepted it for smartycraft.ru
     * would be a needless trust expansion.
     */
    single {
        val cfg: ServerProtocolConfig = get()
        val trustGate: CertificateTrustGate = get()
        DirectHttp(OkHttpClient.Builder()
            .connectTimeout(cfg.connectTimeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(cfg.readTimeoutMs, TimeUnit.MILLISECONDS)
            // A refused certificate on the smartycraft host becomes a question the
            // shell can ask, from whichever read hit it. Before this, only the login
            // form could ask -- so the roster and the news, neither of which needs a
            // session, were unreadable until the user had signed in.
            .addInterceptor(CertificateTrustInterceptor(trustGate) { cfg.sslBypassHost })
            // HTTP/1.1 only. This channel carries the pack downloads, which are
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
            .build())
    }

    /**
     * Default (smartycraft) [HttpClientProvider] -- hands out the bypass
     * client while a grant for the smartycraft host is live, the direct one
     * otherwise. Reading the bypass set per request rather than at
     * construction is what lets a grant made mid-session take effect on the
     * next call instead of after a relaunch.
     *
     * This choice is routing, not enforcement: the bypass client scopes its
     * own relaxation to granted hosts, so picking it for a request to some
     * other host still validates that host normally.
     */
    single {
        val cfg: ServerProtocolConfig = get()
        val bypasses: SslBypassStore = get()
        val direct   = buildHttpClient(get<DirectHttp>().client,   get())
        val insecure = buildHttpClient(get<BypassHttp>().client, get())
        HttpClientProvider {
            if (bypasses.isBypassed(cfg.sslBypassHost)) insecure else direct
        }
    }

    /**
     * Direct-channel [HttpClientProvider], as a [DirectChannel]. Take this
     * for any outbound call that must never inherit a bypass the user
     * granted for the smartycraft host -- see routing notes in
     * [HttpClientProvider].
     */
    //
    // Redirects are left to Ktor here. OkHttp follows them on its own unless told
    // not to, https to plaintext http included, and Ktor's handling, which refuses
    // that downgrade, then never sees one. This channel fetches whatever a pack
    // manifest names, so a redirect is one more address it did not choose. The
    // OkHttp client itself keeps following them for Coil, which asks it directly.
    single {
        val direct = buildHttpClient(withoutOwnRedirects(get<DirectHttp>().client), get())
        DirectChannel(HttpClientProvider { direct })
    }

    /**
     * The one downloader. Every path that writes network bytes to disk goes
     * through it, so retry, resume, block-parallel transfer, verification and the
     * concurrency decision are the same wherever the bytes came from.
     *
     * Bound to the direct channel: the runtime CDNs, the mirror, the JDK hosts and
     * GitHub all keep strict TLS, and none of them has any business inheriting an
     * SSL bypass the user granted for the smartycraft host.
     */
    single { TransferEngine(get<DirectChannel>().provider, kept = get()) }

    /** What installs that did not finish had downloaded. Tidied once a run, off the thread that asks for it. */
    single {
        KeptDownloads(get<Path>().resolve("downloads").resolve("kept"))
            .also { get<CoroutineScope>().launch(Dispatchers.IO) { it.prune() } }
    }

    /**
     * The same downloader on the smartycraft channel, for the bytes that come from
     * the SC client distribution.
     *
     * Two instances rather than one because the channel decision is not the
     * engine's to make: this one follows the bypass-aware provider, so a grant the
     * user made for the smartycraft host applies to its transfers and to nothing
     * else. They also each keep their own concurrency controller, which is right --
     * they are measuring different hosts.
     */
    single { SmartyCraftTransfers(TransferEngine(get<HttpClientProvider>())) }

    /**
     * Smartycraft-routed `okhttp3.Call.Factory` for callers that consume the
     * OkHttp call API directly (Coil's image fetcher today; no Ktor [HttpClient]
     * adapter on its side). Mirrors the per-request channel decision the
     * default smartycraft [HttpClientProvider] makes; both must agree, or
     * Nexira's news strip and skin images would route differently from the
     * auth / protocol traffic that uses [HttpClientProvider].
     *
     * Keeping the two implementations in one file makes the divergence
     * surface concrete: any future change to the routing rule touches both
     * adjacent registrations under one diff.
     */
    single<Call.Factory> {
        val direct   = get<DirectHttp>().client
        val insecure = get<BypassHttp>().client
        val bypasses: SslBypassStore = get()
        Call.Factory { request ->
            // The request's own host, not the configured smartycraft one. This
            // factory backs the process-wide Coil loader, so keying on a fixed
            // host meant a grant for smartycraft also relaxed pack art from the
            // mirror and Modrinth.
            val client = if (bypasses.isBypassed(request.url.host)) insecure else direct
            client.newCall(request)
        }
    }

    // ── Conduit (network refactor) ──────────────────────────────────────────
    // IServerProtocol abstracts all `*.smartycraft.ru` traffic so repositories
    // don't know URL paths or `action=` strings. It follows the bypass-aware
    // provider, so the "connect anyway" login retry needs no protocol of its
    // own: the grant is recorded before the retry runs.
    //
    // Wire spec lives in docs/dev/smartycraft-v1-protocol.md.

    // ServerProtocolConfig -- Conduit Phase 3. Loads from
    // <dataDir>/server-config.json with smartycraft.ru defaults if absent.
    // Optional system-property override nexira.conduit.baseurl gates a runtime
    // base URL change for Mirror development / test environments (gated by
    // ExperimentalConduitOverride opt-in inside the loader).
    single<ServerProtocolConfig> {
        ServerProtocolConfigLoader(get()).load(get<Path>())
    }

    // MsaConfig -- Microsoft OAuth client id, blank by default (sign-in disabled).
    // Loads from <dataDir>/msa-config.json; nexira.msa.clientId / NEXIRA_MSA_CLIENT_ID
    // override the client id. Blank keeps the launcher at Phase A behavior.
    single<MsaConfig> {
        MsaConfigLoader(get()).load(get<Path>())
    }

    single { LauncherHashCache(
        dataDir        = get<Path>().toFile(),
        clientProvider = get<HttpClientProvider>(),
        config         = get<ServerProtocolConfig>(),
    ) }

    single<IServerProtocol> {
        SmartycraftV1Protocol(get<HttpClientProvider>(), get(), get<LauncherHashCache>(), get<ServerProtocolConfig>())
    }

    // Repositories -- thin adapters over IServerProtocol.
    single { SkinRepository(get<IServerProtocol>()) }
}

// ── App composition modules ─────────────────────────────────────────────────
// The engine's services in intent-named parts, so the auth and mirror pieces have
// clean seams and the inline assembly (LoaderRegistry, SmrtPackCaches, the
// dashboard cache) lives in named factories below. All are declared together, so
// which part a service is in does not affect resolution, only grouping.

/**
 * Auth + credential storage seam. The load-bearing target of the client-auth
 * extraction: keyring, credential manager, and the SmartyCraft auth provider.
 */
fun Declarations.auth() {
    // Legacy keyring + AES reader, kept one release for the migration shim. Lazy
    // single: built -- and the old keyring probed -- only when CredentialsManager
    // hits a pre-v5 credentials.json and resolves the provider lambda below.
    single { LegacyCredentialsManager(get(), get(), get<IKeyringStorage>()) }
    single { CredentialsManager(get(), get(), get<SecretVault>(), legacyProvider = { get() }) }
    // Interface aliases for the launch-flow seam. LauncherController binds the
    // I* slices; other consumers keep the concrete type. get<Concrete>() reuses
    // the single instance rather than building a second.
    single<ICredentialStore> { get<CredentialsManager>() }
    single<AccountStore> { get<CredentialsManager>() }

    // One instance, whatever channel it reaches the host on. It holds the session
    // cache and the pending second-factor state, and a second instance for the
    // bypassed channel kept its own copy of both: a code completed through one was
    // unknown to the other, which the launch asked next. The channel is the
    // protocol's choice per request, so the bypass never needed a provider.
    single<AuthProvider> {
        SmartyCraftAuthProvider(get<IServerProtocol>(), registerUrl = "${get<ServerProtocolConfig>().baseUrl}/register")
    }

    // Offline-play provider + the Microsoft provider + the registry the content
    // router and launch gate consult. Microsoft is always constructible but only
    // JOINS the registry -- and so surfaces in the login UI and activates its
    // launch gate -- when a client id is configured. It uses the "direct" HTTP
    // client so login.microsoftonline.com / xboxlive keep strict TLS whatever
    // bypass the user granted for the SC host.
    single { OfflineAuthProvider() }
    single { MsaAuthProvider(get<DirectChannel>().provider, get<MsaConfig>().clientId) }
    single {
        AuthProviderRegistry(
            buildList {
                add(get<AuthProvider>())
                add(get<OfflineAuthProvider>())
                if (get<MsaConfig>().enabled) add(get<MsaAuthProvider>())
            },
        )
    }
}

/**
 * Cross-cutting disk cache layer (TTL + stale-while-revalidate). CacheFactory
 * shares the app Json, the process-lifetime IO scope, and a system clock; the
 * per-endpoint pack-metadata namespaces live in the [smrtPackCaches] factory.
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
    // Icon processor is bound by the UI module (ImageIO lives outside the
    // headless engine); a GUI-less assembly scans without one.
    single { InstanceContentScanner(get(), find<IconProcessor>()) }
    single { smrtPackCaches() }
    single { modrinthCaches() }
}

/**
 * Hivens mirror: pack client + sync, the Smarty -> open-smrt interop swap, the
 * SC-bound authlib swap, the pack installers, and the per-mod icon resolver.
 */
fun Declarations.mirror() {
    // Hivens Mirror sync. Uses the "direct" HttpClient because
    // smrt.hivens.dev and Modrinth are public CDN-fronted endpoints
    // that must not inherit an SSL bypass granted for the SC host.
    // Always wired so toggling on at runtime requires no graph rebuild.
    single { SmrtPackClient(get<DirectChannel>().provider, caches = get()) }
    single<IMirrorPackClient> { get<SmrtPackClient>() }
    single { ModrinthClient(get<DirectChannel>().provider, get(), caches = get()) }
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
    single { SmrtSyncService(get(), get()) }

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

    // SC-bound pack authlib swap. Default (smartycraft) channel: the patched jar
    // is pulled from the SC client distribution, the same source the pack's own
    // sync reads.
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
            languages = { reading?.tags() ?: listOf(settings.getSettings().locale) },
        )
    }
    // One PackUpdater above, routing to the updater of the source each instance came
    // from. The UI injects the interface and knows nothing of the split, which is the
    // point, since the alternative was every caller testing the origin itself. A pack
    // whose source cannot be asked keeps its snapshots, rolled back with nothing from it.
    single<PackUpdater> { RoutingPackUpdater(sources = get(), snapshots = SnapshotRollback(get(), get(), get())) }
    // The strict `mods/` sweep a reattach holds a pack to, the same for every source.
    single<ModStraySweep> { SyncStraySweep(get()) }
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
    // Direct channel -- Maven Central LWJGL/JInput natives keep strict TLS.
    single { EnvironmentPreparer() }
    single {
        val protocol = get<ServerProtocolConfig>()
        GameCommandBuilder(AuthlibRedirect(launcherUrl = "${protocol.baseUrl}/launcher/", sessionHost = protocol.sslBypassHost))
    }

    // Canonical runtime provisioner -- vanilla + loader libraries from the
    // official Mojang/Forge CDNs into the shared roots. Direct channel: these
    // CDNs keep strict TLS (same rationale as JavaManagerService).
    single { ForgeLegacyResolver(get<DirectChannel>().provider, get(), get(), cacheDir = get<Path>().resolve("loader-cache")) }
    single { loaderRegistry() }
    single {
        RuntimeProvisioner(
            librariesDir = get<PlatformPaths>().librariesDir,
            assetsDir = get<PlatformPaths>().assetsDir,
            clientProvider = get<DirectChannel>().provider,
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
            dataDirectory        = get(),
            appScope             = get(),
            work                 = get(),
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
    /**
     * Crash report generator + dialog presenter. Main.kt constructs its
     * own instance before the services for the uncaught-exception handler; this
     * declaration covers what comes after them (none today, but the
     * dependency contract makes it injectable for future Composables
     * that want to trigger a manual report).
     */
    single { CrashReporter(get()) }

    single<ISettingsService> {
        val dataDir: Path = get()
        SettingsService(get(), dataDir.resolve(Storage.SETTINGS_FILE))
    }

    // Replays the persisted mimicVersionOverride into its global state
    // holder at start, so the values are live before the first protocol call.
    single(eager = true) { SettingsRestoreHook(get()) }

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
        val instances = get<Path>().resolve("instances")
        EarlyScreenRestore(
            get<CoroutineScope>().launch {
                val n = EarlyLoadingScreen.restoreAll(instances)
                if (n > 0) LoggerFactory.getLogger("EarlyLoadingScreen").info("Put back fml.toml in {} instance(s)", n)
            },
        )
    }

    // The news archive, read from the site's paginated index rather than from the
    // dashboard payload -- which carries three entries and is why a widget asked
    // for twenty showed three. Same channel as the rest of the smartycraft
    // traffic; the dashboard stays the floor when the site cannot be read.
    single<INewsFeed> {
        val protocol: IServerProtocol = get()
        val config: ServerProtocolConfig = get()
        val floor = dashboardNewsCache()
        SmartyCraftNewsFeed(
            clientProvider = get<HttpClientProvider>(),
            config = config,
            dashboardNews = {
                floor.read("dashboard", forceRefresh = false) {
                    protocol.loader().news.map { it.toNewsItem(config.baseUrl) }
                }
            },
            cache = newsCache(),
        )
    }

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

    // Pack registry on Xodus (<dataDir>/db): installed PackInstances persisted one
    // entry per id so a mutation is an O(1) put, not a full-file rewrite. Migrates a
    // legacy packs.json on first open (renamed to *.migrated). Empty -> empty list.
    single<IPackRepository> {
        val dataDir: Path = get()
        XodusPackRepository(
            dbDir = dataDir.resolve("db"),
            legacyPacksFile = dataDir.resolve(Storage.PACKS_FILE),
            json = get(),
        )
    }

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

/** The direct channel's OkHttp client: strict TLS, no per-host exception. */
class DirectHttp(val client: OkHttpClient)

/** The bypass channel's OkHttp client, which skips verification only for a host the person granted a bypass. */
class BypassHttp(val client: OkHttpClient)

/** The direct channel as a [HttpClientProvider], for a call that must never inherit a bypass granted for the SmartyCraft host. */
class DirectChannel(val provider: HttpClientProvider)

/** The downloader on the SmartyCraft channel, which follows a bypass the person granted for that host. */
class SmartyCraftTransfers(val engine: TransferEngine)

/** The restore of the loading screens a session left changed, started once a run. */
class EarlyScreenRestore(val job: Job)

// ── Module factories ────────────────────────────────────────────────────────

/**
 * Pack-metadata cache namespaces. The Browse listing is kept for a month and
 * polled while Browse is open. The per-pack summary changes occasionally and is
 * served stale for a day on an outage. Manifests change on a pack release, but
 * pinned-version manifests are immutable and are served stale for a week.
 */
private fun Maker.smrtPackCaches(): SmrtPackCaches {
    val f: CacheFactory = get()
    val min = 60_000L
    val hour = 60 * min
    val day = 24 * hour
    return SmrtPackCaches(
        // An empty listing is not stored. This one is on disk, so a mirror that
        // answered once with nothing would otherwise serve that nothing for weeks,
        // across restarts -- the case shouldStore is documented for. Kept long
        // because it is what Browse draws while it asks: an open Browse polls the
        // mirror itself (the mirror source module's listing), so the TTL is only when an ambient
        // read considers the copy worth asking about again.
        listing = f.create(
            "pack-listing",
            SmrtPackListing.serializer(),
            CacheConfig(ttlMs = 5 * min, staleTtlMs = 30 * day, shouldStore = { it.packs.isNotEmpty() }),
        ),
        summary = f.create("pack-summary", SmrtPackSummary.serializer(), CacheConfig(ttlMs = 10 * min, staleTtlMs = day)),
        manifest = f.create("pack-manifest", SmrtPackManifest.serializer(), CacheConfig(ttlMs = 10 * min, staleTtlMs = 7 * day)),
        versions = f.create("pack-versions", SmrtManifestVersions.serializer(), CacheConfig(ttlMs = 5 * min, staleTtlMs = day)),
        // Stored even when empty: unlike the official listing, a mirror with no
        // community packs yet is the ordinary answer and not a glitch to wait out.
        community = f.create(
            "pack-community",
            ListSerializer(SmrtCommunityPack.serializer()),
            CacheConfig(ttlMs = 5 * min, staleTtlMs = 30 * day),
        ),
    )
}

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

/**
 * The dashboard payload's news, cached (single-flight + 10-min SWR) so the
 * archive's floor is not a fresh upstream call every time a page fails to
 * parse. Empty results are not stored -- an outage must not become the answer
 * for the next ten minutes.
 */
private fun Maker.dashboardNewsCache() =
    get<CacheFactory>().createInMemory<List<NewsItem>>(
        "dashboard-news",
        CacheConfig(
            ttlMs = 10 * 60_000L,
            staleTtlMs = Long.MAX_VALUE,
            maxEntries = 4,
            shouldStore = { it.isNotEmpty() },
        ),
    )

/**
 * Loader resolution registry. "forge" routes to legacy (<=1.12.2) or the modern
 * installer by MC version; modern loaders run the official installer headless,
 * caching output under loader-cache/ so re-launches skip the multi-minute install.
 */
private fun Maker.loaderRegistry(): LoaderRegistry {
    val loaderCacheDir: Path = get<Path>().resolve("loader-cache")
    // The official installers run as a process, so only a host that can start one
    // supplies a runner. Without it Forge from 1.13 and NeoForge are not offered.
    val installers = find<InstallerRunner>()
    return LoaderRegistry(
        listOfNotNull(
            ForgeResolver(
                legacy = get<ForgeLegacyResolver>(),
                modern = installers?.let { ModernInstallerResolver.forge(get<DirectChannel>().provider, get(), get(), it, loaderCacheDir) },
            ),
            installers?.let { ModernInstallerResolver.neoforge(get<DirectChannel>().provider, get(), get(), it, loaderCacheDir) },
            FabricLikeResolver(get<DirectChannel>().provider, get(), "fabric", FabricLikeResolver.FABRIC_META, loaderCacheDir),
            FabricLikeResolver(get<DirectChannel>().provider, get(), "quilt", FabricLikeResolver.QUILT_META, loaderCacheDir),
            FabricLikeResolver(get<DirectChannel>().provider, get(), "legacy-fabric", FabricLikeResolver.LEGACY_FABRIC_META, loaderCacheDir),
            CleanroomResolver(get<DirectChannel>().provider, get(), get(), cacheDir = loaderCacheDir),
            Lwjgl3ifyResolver(get<DirectChannel>().provider, get(), cacheDir = loaderCacheDir),
            LiteLoaderResolver(get<DirectChannel>().provider, get(), cacheDir = loaderCacheDir),
        ),
    )
}

// ── Helpers ───────────────────────────────────────────────────────────────────

/** Wraps the given [OkHttpClient] in a Ktor [HttpClient] with our shared timeouts, headers, and JSON content-negotiation. */
/**
 * [client] with OkHttp's own redirect following off, so the Ktor client built on
 * it handles redirects itself. Shares [client]'s pool and dispatcher.
 */
internal fun withoutOwnRedirects(client: OkHttpClient): OkHttpClient =
    client.newBuilder().followRedirects(false).followSslRedirects(false).build()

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
            header("User-Agent", "SMARTYlauncher/${Protocol.MIMIC_LAUNCHER_VERSION}")
            contentType(ContentType.Application.Json)
        }
    }

/**
 * TLS for the bypass channel, scoped to the host the connection is actually
 * being made to.
 *
 * A bypass is a grant for one host. Building a client that trusts everything
 * and then choosing that client by a rule elsewhere makes the choosing rule
 * the security boundary, and a rule in a DI lambda is a poor place for one:
 * the process-wide Coil loader shares this client, so a grant for the
 * SmartyCraft host used to turn certificate checking off for pack art from
 * the mirror and from Modrinth too.
 *
 * Here the peer's own name decides. Verification is skipped only while
 * [bypasses] holds a live grant for that exact host; every other host on
 * the same client gets full platform validation. Which client a call site
 * picks is then a routing detail, not a security decision.
 */
private fun buildBypassScopedSsl(bypasses: SslBypassStore): Pair<SSLSocketFactory, X509TrustManager> {
    val platform = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        .apply { init(null as KeyStore?) }
        .trustManagers
        .filterIsInstance<X509ExtendedTrustManager>()
        .first()

    // Custom on purpose: it hands every check to the platform's manager except for a
    // host the person granted a bypass, matched by the peer's name, see above.
    @Suppress("CustomX509TrustManager")
    val trustManager = object : X509ExtendedTrustManager() {
        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String, socket: Socket?) {
            if (granted(bypasses, peerHostOf(socket))) return
            platform.checkServerTrusted(chain, authType, socket)
        }

        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String, engine: SSLEngine?) {
            if (granted(bypasses, engine?.peerHost)) return
            platform.checkServerTrusted(chain, authType, engine)
        }

        /**
         * The socket-less overload carries no peer identity, so there is no
         * host to match a grant against. Validate for real rather than guess.
         * OkHttp always takes one of the overloads above.
         */
        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) =
            platform.checkServerTrusted(chain, authType)

        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String, socket: Socket?) =
            platform.checkClientTrusted(chain, authType, socket)

        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String, engine: SSLEngine?) =
            platform.checkClientTrusted(chain, authType, engine)

        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) =
            platform.checkClientTrusted(chain, authType)

        override fun getAcceptedIssuers(): Array<X509Certificate> = platform.acceptedIssuers
    }

    val ctx = SSLContext.getInstance("TLS")
    ctx.init(null, arrayOf<TrustManager>(trustManager), SecureRandom())
    return ctx.socketFactory to trustManager
}

/** True when the user currently holds a bypass for [host]. Null host never matches. */
private fun granted(bypasses: SslBypassStore, host: String?): Boolean =
    host != null && bypasses.isBypassed(host)

/**
 * Peer name for an in-progress handshake. `handshakeSession` is the JSSE hook
 * meant for exactly this window; `socket.inetAddress` is deliberately not used,
 * since it would resolve a name by reverse DNS and match a grant against
 * something the user never agreed to.
 */
private fun peerHostOf(socket: Socket?): String? =
    (socket as? SSLSocket)?.handshakeSession?.peerHost

/**
 * Hostname verification for the bypass channel: skipped for a host under a
 * live grant, the platform check for everything else.
 */
private fun bypassScopedHostnameVerifier(bypasses: SslBypassStore): HostnameVerifier {
    val platform = HttpsURLConnection.getDefaultHostnameVerifier()
    return HostnameVerifier { host, session -> granted(bypasses, host) || platform.verify(host, session) }
}
