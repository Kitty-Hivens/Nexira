package dev.hivens.packs

import dev.hivens.packs.api.InstanceFolders
import dev.hivens.activity.api.ActivityApi
import dev.hivens.accounts.LaunchIdentity
import dev.hivens.accounts.LaunchSessions
import dev.hivens.auth.NameAuthProvider
import dev.hivens.catalogue.api.CatalogueApi
import dev.hivens.catalogue.api.PackDetails
import dev.hivens.catalogue.api.PackSources
import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.core.api.catalogue.CataloguePack
import dev.hivens.core.api.catalogue.CataloguePackVersion
import dev.hivens.accounts.api.AccountsApi
import dev.hivens.packs.api.PackRepository
import dev.hivens.core.api.interfaces.ISettingsService
import dev.hivens.packs.api.PackOrigin
import dev.hivens.core.update.PackUpdateStatusHub
import dev.hivens.core.update.PackUpdater
import dev.hivens.catalogue.api.VersionChannel
import dev.hivens.launcher.PackInstallService
import dev.hivens.launcher.PackOperationService
import dev.hivens.launcher.instance.InstanceContentUpdater
import dev.hivens.launcher.instance.PackInstanceService
import dev.hivens.launcher.platform.PlatformPaths
import dev.hivens.launcher.sources.PackArt
import dev.hivens.launcher.sources.PackArtResolver
import dev.hivens.launch.LauncherController
import dev.hivens.packs.api.InstallRequest
import dev.hivens.packs.api.PackKeys
import dev.hivens.launch.api.LaunchApi
import dev.hivens.launch.api.LaunchKeys
import dev.hivens.launch.api.LaunchView
import dev.hivens.packs.api.PacksApi
import dev.hivens.module.api.CompiledModule
import dev.hivens.scope.KeyContribution
import dev.hivens.module.api.ModuleContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.module.api.ModuleStrings
import dev.hivens.widget.api.SystemKeys
import dev.hivens.scope.command
import dev.hivens.services.find
import dev.hivens.scope.flowSource
import dev.hivens.services.get
import dev.hivens.scope.service
import dev.hivens.module.ApiVersion
import dev.hivens.services.ScopeLevel
import dev.hivens.scope.DataSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger("PacksModule")

/**
 * The packs and launch module as the application carries it: compiled in, and
 * brought in by a document that names [PacksApi.ID] like any jar would be.
 */
object PacksModule : CompiledModule {
    override val id: String = PacksApi.ID
    override val name: String = NAME
    override val strings: ModuleStrings = ModuleStrings.resources(PacksModule::class.java, PacksApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(PacksApi.ID to PacksApi.VERSION)

    // The session a launch runs as is the accounts module's, read where it is brought in.
    // Starting a game is the launch module's, and a pack that cannot be launched is not what this module is for.
    override val requires: Map<String, ApiVersion> = mapOf(LaunchApi.ID to LaunchApi.VERSION)

    // What the launcher is doing is the activity module's list, which the work on packs is told to where it is brought in.
    override val uses: Map<String, ApiVersion> = mapOf(
        CatalogueApi.ID to CatalogueApi.VERSION,
        AccountsApi.ID to AccountsApi.VERSION,
        ActivityApi.ID to ActivityApi.VERSION,
    )
    override val contributions: List<ModuleContribution> = listOf(PackKeysContribution, PackActivitySource)

    private const val NAME = "packs.name"
}

/**
 * Every key in [PackKeys], answered over the launcher's engine, and the services
 * behind them: the pack actions, the reattach previews and the operation outcomes,
 * one each for the app.
 *
 * The engine's own services and [PacksHost] are what the host offers every module alike.
 * A source maps
 * the engine's records into the API's plain data as they change, on the app level's
 * coroutines.
 */
object PackKeysContribution : KeyContribution {
    override val id: String = "packs.keys"
    override val label: String = "Packs"

    override fun declare(keys: ModuleKeys) {
        keys.service(ScopeLevel.App) { context ->
            val services = context.services
            LauncherPackActions(
                controller     = services.get<LauncherController>(),
                host           = services.get<PacksHost>(),
                installService = services.get<PackInstallService>(),
                operations     = services.get<PackOperationService>(),
                updater        = services.get<PackUpdater>(),
                hub            = services.get<PackUpdateStatusHub>(),
                instances      = services.get<PackInstanceService>(),
            ) as PackActions
        }
        keys.service(ScopeLevel.App) { context ->
            val instances = context.services.get<PackInstanceService>()
            val packs = context.services.get<PackRepository>()
            ReattachPreviews(
                // The record as it is when measured, not as it was asked about: a
                // preview measured again after work on the pack reads what that work left.
                measure    = { pack -> instances.previewReattach(packs.get(pack.id) ?: pack) },
                operations = context.services.get<PackOperationService>().operations,
                scope      = context.coroutineScope,
                discard    = instances::discardReattachPreview,
            )
        }
        keys.service(ScopeLevel.App) { context ->
            PackOutcomes(context.services.get<PackOperationService>().operations, context.coroutineScope)
        }

        keys.source(PackKeys.Library, sample = { emptyList() }) { app ->
            val art = app.services.get<PackArtResolver>()
            mapped(app.services.get<PackRepository>().observe(), app.coroutineScope) { all ->
                all.map { it.toPackView(art.cached(it) ?: PackArt.NONE) }
            }
        }
        keys.source(PackKeys.Launches, sample = { emptyMap() }) { app ->
            flowSource(app.services.get<PacksHost>().launches)
        }
        keys.source(PackKeys.Installs, sample = { emptyMap() }) { app ->
            mapped(app.services.get<PackActions>().installs, app.coroutineScope) { all -> all.mapValues { (_, it) -> it.toView() } }
        }
        keys.source(PackKeys.Updates, sample = { emptyMap() }) { app ->
            mapped(app.services.get<PackUpdateStatusHub>().statuses, app.coroutineScope) { all -> all.mapValues { (_, it) -> it.toView() } }
        }
        keys.source(PackKeys.Operations, sample = { emptyMap() }) { app ->
            flowSource(app.services.get<PackOutcomes>().all)
        }
        keys.source(PackKeys.ReattachPreviews, sample = { emptyMap() }) { app ->
            mapped(app.services.get<ReattachPreviews>().previews, app.coroutineScope) { all -> all.mapValues { (_, it) -> it.toView() } }
        }

        keys.source(PackActivitySource.key, sample = { emptyList() }) { app ->
            val services = app.services
            flowSource(
                packActivities(
                    PackWork(
                        installs = services.get<PackInstallService>().installs,
                        operations = services.get<PackOperationService>().operations,
                        updates = services.get<PackUpdateStatusHub>().statuses,
                        content = services.get<InstanceContentUpdater>().runs,
                        launches = services.get<PacksHost>().launches,
                        launch = app.find(LaunchKeys.Launch)?.state ?: flowOf(LaunchView.Idle),
                        packs = services.get<PackRepository>().observe(),
                        iconOf = { pack -> services.get<PackArtResolver>().cached(pack)?.iconUrl },
                    ),
                    app.coroutineScope,
                ),
            )
        }

        // What is done to packs is the same whoever asks. A launch runs as the session
        // the accounts module keeps, read at the press, and as nobody where no accounts
        // module is brought in.
        keys.command(PackKeys.LaunchPack) { app ->
            val services = app.services
            val host = services.get<PacksHost>()
            val packs = services.get<PackRepository>()
            val actions = services.get<PackActions>()
            val settings = services.get<ISettingsService>()
            val byName = services.find<NameAuthProvider>()
            command { id ->
                val identity = services.find<LaunchSessions>()?.identity ?: LaunchIdentity.Nobody
                launchPack(id, identity, packs, actions, settings, byName, host, app.coroutineScope)
            }
        }
        keys.command(PackKeys.StopPack) { app -> command(app.services.get<PackActions>()::stop) }
        keys.command(PackKeys.InstallPack) { app ->
            val actions = app.services.get<PackActions>()
            command { request -> install(request, app.services.find<PackSources>(), actions, app.coroutineScope) }
        }
        keys.command(PackKeys.DismissInstall) { app -> command(app.services.get<PackActions>()::dismissInstall) }
        keys.command(PackKeys.CancelInstall) { app -> command(app.services.get<PackActions>()::cancelInstall) }
        keys.command(PackKeys.UpdatePack) { app ->
            val packs = app.services.get<PackRepository>()
            val actions = app.services.get<PackActions>()
            command { id -> updatePack(id, packs, actions) }
        }
        keys.command(PackKeys.DeletePack) { app ->
            val packs = app.services.get<PackRepository>()
            val actions = app.services.get<PackActions>()
            val outcomes = app.services.get<PackOutcomes>()
            command { id -> deletePack(id, packs, actions, outcomes, app.coroutineScope) }
        }
        keys.command(PackKeys.PreviewReattach) { app ->
            val packs = app.services.get<PackRepository>()
            val previews = app.services.get<ReattachPreviews>()
            command { id -> previewReattach(id, packs, previews) }
        }
        keys.command(PackKeys.ForgetReattachPreview) { app -> command(app.services.get<ReattachPreviews>()::forget) }
        keys.command(PackKeys.ReattachPack) { app ->
            val packs = app.services.get<PackRepository>()
            val actions = app.services.get<PackActions>()
            command { request -> reattachPack(request.packId, request.confirmation.toEngine(), packs, actions) }
        }
        // Opened by the system the launcher runs on, which the host answers for every module.
        keys.command(PackKeys.OpenFolder) { app ->
            val packs = app.services.get<PackRepository>()
            val instances = InstanceFolders.under(app.services.get<PlatformPaths>().dataDir)
            command { id ->
                val pack = packs.observe().value.firstOrNull { it.id == id } ?: return@command
                app.findCommand(SystemKeys.OpenFolder)?.run(instances.resolve(pack.instanceDirName).toString())
            }
        }
    }
}

/**
 * [flow] read through [transform], as a source that holds its first value at once
 * and follows on [scope] for as long as the level lives.
 */
private fun <A, B> mapped(flow: StateFlow<A>, scope: CoroutineScope, transform: (A) -> B): DataSource<B> =
    flowSource(flow.map(transform).stateIn(scope, SharingStarted.Eagerly, transform(flow.value)))

/**
 * Looks [request] up in its source and installs that build. The source is the one the
 * catalogue lists, by its id exactly as the request names it, opened where the catalogue
 * opened it, so a source the catalogue refused is not installed from either. It answers
 * over the network, so this runs on [scope]. No catalogue, a source it does not list, a
 * pack the source does not list, or a build the pack does not have installs nothing and
 * is logged.
 */
private fun install(request: InstallRequest, sources: PackSources?, actions: PackActions, scope: CoroutineScope) {
    val catalogue = sources?.listing(request.origin)
    if (catalogue == null) {
        log.warn("Not installing {}: the catalogue lists no source '{}'", request.packId, request.origin)
        return
    }
    scope.launch {
        try {
            val details = catalogue.details(request.packId)
            val version = details.versions.firstOrNull { it.id == request.versionId }
                ?: catalogue.versions(request.packId).firstOrNull { it.id == request.versionId }
            if (version == null) {
                log.warn("Not installing {}: its source lists no build {}", request.packId, request.versionId)
                return@launch
            }
            actions.install(details.toCataloguePack(), version.toCataloguePackVersion())
        } catch (e: Throwable) {
            // A source's own code may fail to link as well as throw. Neither takes the command down.
            if (e is CancellationException || (e !is Exception && e !is LinkageError)) throw e
            log.warn("Not installing {}: its source '{}' could not be asked", request.packId, request.origin, e)
        }
    }
}

/** The pack a page describes, as the card the engine's installer takes. */
internal fun PackDetails.toCataloguePack(): CataloguePack =
    CataloguePack(origin = PackOrigin(origin), id = id, title = title, tagline = tagline, iconUrl = iconUrl, bannerUrl = bannerUrl)

/** A build as the engine's installer takes it. */
internal fun ProjectBuild.toCataloguePackVersion(): CataloguePackVersion = CataloguePackVersion(
    id = id,
    name = name,
    versionNumber = versionNumber,
    mcVersions = gameVersions,
    loaders = loaders,
    downloadUrl = download?.url,
    downloadSha1 = download?.sha1,
    downloadSize = download?.size ?: -1L,
    channel = VersionChannel.of(versionType, versionNumber),
    publishedAt = datePublished.ifBlank { null },
    changelog = changelog,
    downloads = downloads,
    modsCount = modsCount,
    sizeBytes = sizeBytes,
)
