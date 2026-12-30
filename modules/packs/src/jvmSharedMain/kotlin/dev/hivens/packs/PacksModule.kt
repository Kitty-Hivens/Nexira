package dev.hivens.packs

import dev.hivens.app.files.api.AppFilesApi
import dev.hivens.app.files.api.AppFiles
import dev.hivens.packs.api.PackFormatContribution
import dev.hivens.system.api.SystemApi
import dev.hivens.accounts.sessions.api.AccountSessionsApi
import dev.hivens.accounts.sessions.api.LaunchIdentity
import dev.hivens.accounts.sessions.api.LaunchSessions
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.AccountsApi
import dev.hivens.accounts.provider.api.AccountProviderApi
import dev.hivens.activity.api.ActivityApi
import dev.hivens.catalogue.api.CatalogueApi
import dev.hivens.catalogue.api.CatalogueKeys
import dev.hivens.catalogue.api.PackDetails
import dev.hivens.catalogue.api.PackSources
import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.console.api.ConsoleApi
import dev.hivens.filepicker.api.FilePickerApi
import dev.hivens.i18n.api.I18nApi
import dev.hivens.packs.api.InstanceWorkRegistry
import dev.hivens.launch.api.LaunchApi
import dev.hivens.launch.api.LaunchKeys
import dev.hivens.launch.api.LaunchView
import dev.hivens.launch.runtime.RuntimeProvisioner
import dev.hivens.launcher.instance.InstanceContentUpdater
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.HostGates
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.notices.api.NoticesApi
import dev.hivens.pack.versions.page.api.PackVersionsPageApi
import dev.hivens.notices.api.NoticesKeys
import dev.hivens.packs.notices.LookedAt
import dev.hivens.packs.api.BuildDownload
import dev.hivens.packs.api.InstallRequest
import dev.hivens.packs.api.InstanceFolders
import dev.hivens.packs.api.LaunchTarget
import dev.hivens.packs.api.OperationStatus
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackKeys
import dev.hivens.packs.api.PackOperationKind
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.PackRepository
import dev.hivens.packs.api.PackView
import dev.hivens.packs.api.PacksApi
import dev.hivens.packs.api.SourceBuild
import dev.hivens.packs.instance.InstanceSizeService
import dev.hivens.packs.instance.PackInstanceService
import dev.hivens.packs.launches.LaunchNotices
import dev.hivens.packs.launches.PackLaunches
import dev.hivens.packs.launches.packLaunchTargets
import dev.hivens.packs.notices.PackNotices
import dev.hivens.packs.sources.SourceWorks
import dev.hivens.packs.update.PackSettingsDomain
import dev.hivens.packs.update.PackStartup
import dev.hivens.packs.update.PackUpdateStatusHub
import dev.hivens.profile.page.api.ProfilePageApi
import dev.hivens.scope.DataSource
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.LevelContext
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.SourceKey
import dev.hivens.scope.command
import dev.hivens.scope.flowSource
import dev.hivens.services.LevelServices
import dev.hivens.services.ScopeLevel
import dev.hivens.services.find
import dev.hivens.services.get
import dev.hivens.system.api.SystemKeys
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger("PacksModule")

/**
 * The packs and launch module as the application carries it: compiled in.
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
    // How an install or an update ended is posted where something keeps the notices, in the language the localization module answers.
    override val uses: Map<String, ApiVersion> = mapOf(
        AppFilesApi.ID to AppFilesApi.VERSION,
        SystemApi.ID to SystemApi.VERSION,
        CatalogueApi.ID to CatalogueApi.VERSION,
        AccountsApi.ID to AccountsApi.VERSION,
        // Who a game is started as, and the session it is started with.
        AccountSessionsApi.ID to AccountSessionsApi.VERSION,
        AccountProviderApi.ID to AccountProviderApi.VERSION,
        // The session carries a token, so the accounts hand it only to a module that asks for secrets.
        HostGates.SECRETS to ApiVersion(1, 0),
        ActivityApi.ID to ActivityApi.VERSION,
        NoticesApi.ID to NoticesApi.VERSION,
        // Where the button of a waiting update leads.
        PackVersionsPageApi.ID to PackVersionsPageApi.VERSION,
        // Where the button of a failed launch leads.
        ConsoleApi.ID to ConsoleApi.VERSION,
        // Where a sign-in is offered in a layout that shows no accounts.
        ProfilePageApi.ID to ProfilePageApi.VERSION,
        FilePickerApi.ID to FilePickerApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
    )
    override val contributionKinds: List<Class<out ModuleContribution>> = listOf(PackFormatContribution::class.java)
    override val contributions: List<ModuleContribution> = listOf(PackKeysContribution, PackActivitySource)

    private const val NAME = "packs.name"
}

/**
 * Every key in [PackKeys], answered over the module's own services ([declareServices]). A source maps their records
 * into the API's plain data as they change, on the app level's coroutines.
 */
object PackKeysContribution : KeyContribution {
    override val id: String = "packs.keys"
    override val label: String = "Packs"

    override fun declare(keys: ModuleKeys) {
        keys.settings(PackSettingsDomain, PackKeys.Settings, PackKeys.UpdateSettings)
        declareServices(keys)
        keys.source(Running) { app ->
            val _ = app.services.get<PackStartup>()
            val launches = app.services.get<LaunchNotices>()
            app.find(NoticesKeys.Board)?.state?.value?.let { board ->
                app.services.get<PackNotices>().postOn(board)
                launches.postOn(board)
                // Said of a pack that has been installed since, it no longer holds.
                val packs = app.services.get<PackRepository>().observe()
                app.coroutineScope.launch { packs.collect { all -> all.forEach { launches.found(it.id) } } }
            }
            flowSource(MutableStateFlow(Unit))
        }

        keys.source(PackKeys.Library, sample = { emptyList() }) { app ->
            val covers = app.packs.get<PackCovers>()
            val packs = app.packs.get<PackRepository>().observe()
            app.find(CatalogueKeys.Sources)?.state?.let { sources ->
                app.coroutineScope.launch { sources.drop(1).collect { covers.askAgain() } }
            }
            fun views(all: List<PackInstance>): List<PackView> = all.map { it.toPackView(covers.of(it)) }
            flowSource(
                combine(packs, covers.resolved) { all, _ -> views(all) }
                    .stateIn(app.coroutineScope, SharingStarted.Eagerly, views(packs.value)),
            )
        }
        keys.source(PackKeys.FileEndings, sample = { listOf("mrpack", "zip") }) { app ->
            val taken = app.services.taken
            flowSource(taken.map(PackArchives::endingsOf).stateIn(app.coroutineScope, SharingStarted.Eagerly, PackArchives.endingsOf(taken.value)))
        }
        keys.source(PackKeys.Launches, sample = { emptyMap() }) { app ->
            flowSource(app.packs.get<PackLaunches>().all)
        }
        keys.source(PackKeys.Installs, sample = { emptyMap() }) { app ->
            mapped(app.packs.get<PackActions>().installs, app.coroutineScope) { all -> all.mapValues { (_, it) -> it.toView() } }
        }
        keys.source(PackKeys.Updates, sample = { emptyMap() }) { app ->
            flowSource(app.packs.get<PackUpdateStatusHub>().statuses)
        }
        keys.source(PackKeys.Operations, sample = { emptyMap() }) { app ->
            flowSource(app.packs.get<PackOutcomes>().all)
        }
        keys.source(PackKeys.ReattachPreviews, sample = { emptyMap() }) { app ->
            flowSource(app.packs.get<ReattachPreviews>().previews)
        }

        keys.source(PackKeys.Work, sample = { emptyMap() }) { app -> flowSource(app.packs.get<InstanceWorkRegistry>().current) }
        keys.source(PackKeys.Sizes, sample = { emptyMap() }) { app ->
            mapped(app.packs.get<InstanceSizeService>().sizes, app.coroutineScope) { all -> all.mapValues { (_, it) -> it.bytes } }
        }
        keys.source(PackKeys.Abilities, sample = { emptyMap() }) { app ->
            val services = app.packs
            flowSource(
                packAbilities(
                    packs = services.get<PackRepository>().observe(),
                    sourcesChanged = app.find(CatalogueKeys.Sources)?.state ?: flowOf(Unit),
                    sources = services.get<SourceWorks>(),
                    instances = services.get<PackInstanceService>(),
                ).stateIn(app.coroutineScope, SharingStarted.Eagerly, emptyMap()),
            )
        }

        keys.source(PackKeys.LaunchTargets, sample = { emptyMap() }) { app ->
            val runtimes = app.packs.get<RuntimeProvisioner>()
            val targets = packLaunchTargets(app.packs.get<PackRepository>().observe(), runtimes::knownTargets)
            flowSource(targets.stateIn(app.coroutineScope, SharingStarted.Eagerly, emptyMap()))
        }

        keys.source(PackActivitySource.key, sample = { emptyList() }) { app ->
            val services = app.packs
            val covers = services.get<PackCovers>()
            flowSource(
                packActivities(
                    PackWork(
                        installs = services.get<PackInstallService>().installs,
                        operations = services.get<PackOperationService>().operations,
                        updates = services.get<PackUpdateStatusHub>().statuses,
                        content = services.get<InstanceContentUpdater>().runs,
                        launches = services.get<PackLaunches>().all,
                        launch = app.find(LaunchKeys.Launch)?.state ?: flowOf(LaunchView.Idle),
                        packs = services.get<PackRepository>().observe(),
                        iconOf = { pack -> covers.of(pack).iconUrl },
                    ),
                    app.coroutineScope,
                ),
            )
        }

        // What is done to packs is the same whoever asks. Who the launcher is signed in as is
        // read at the press, and is nobody where no accounts module is brought in.
        keys.command(PackKeys.LaunchPack) { app -> launching(app).let { launch -> command { id -> launch(id, null) } } }
        keys.command(PackKeys.LaunchInto) { app -> launching(app).let { launch -> command { request -> launch(request.packId, request.target) } } }
        keys.command(PackKeys.PlayOffline) { app ->
            val services = app.packs
            val packs = services.get<PackRepository>()
            val actions = services.get<PackActions>()
            command { id -> installed(id, packs)?.let { val _ = actions.launch(it, offline = true) } }
        }
        keys.command(PackKeys.StopPack) { app -> command(app.packs.get<PackActions>()::stop) }
        keys.command(PackKeys.InstallPack) { app ->
            val actions = app.packs.get<PackActions>()
            command { request -> install(request, app.packs.find<PackSources>(), actions, app.coroutineScope) }
        }
        keys.command(PackKeys.CreatePack) { app -> command(app.packs.get<PackActions>()::create) }
        keys.command(PackKeys.ImportPack) { app -> command(app.packs.get<PackActions>()::import) }
        keys.command(PackKeys.DismissInstall) { app -> command(app.packs.get<PackActions>()::dismissInstall) }
        keys.command(PackKeys.CancelInstall) { app -> command(app.packs.get<PackActions>()::cancelInstall) }
        keys.command(PackKeys.UpdatePack) { app ->
            val packs = app.packs.get<PackRepository>()
            val actions = app.packs.get<PackActions>()
            command { id -> installed(id, packs)?.let(actions::update) }
        }
        keys.command(PackKeys.SwitchPack) { app ->
            val packs = app.packs.get<PackRepository>()
            val actions = app.packs.get<PackActions>()
            command { request -> installed(request.packId, packs)?.let { actions.switchTo(it, request.build) } }
        }
        keys.command(PackKeys.RollbackPack) { app ->
            val packs = app.packs.get<PackRepository>()
            val actions = app.packs.get<PackActions>()
            command { request -> installed(request.packId, packs)?.let { actions.rollback(it, request.snapshotId) } }
        }
        keys.command(PackKeys.RepairPack) { app ->
            val packs = app.packs.get<PackRepository>()
            val actions = app.packs.get<PackActions>()
            command { id -> installed(id, packs)?.let(actions::repair) }
        }
        keys.command(PackKeys.DetachPack) { app ->
            val packs = app.packs.get<PackRepository>()
            val actions = app.packs.get<PackActions>()
            val outcomes = app.packs.get<PackOutcomes>()
            command { id -> runOn(id, PackOperationKind.Detach, packs, outcomes, app.coroutineScope, actions::detach) }
        }
        keys.command(PackKeys.CheckPack) { app ->
            val packs = app.packs.get<PackRepository>()
            val actions = app.packs.get<PackActions>()
            val outcomes = app.packs.get<PackOutcomes>()
            command { id ->
                runOn(id, PackOperationKind.Check, packs, outcomes, app.coroutineScope) { actions.check(it); OperationStatus.Done() }
            }
        }
        keys.command(PackKeys.LookAtBuilds) { app -> command(app.packs.get<LookedAt>()::note) }
        keys.command(PackKeys.DismissOperation) { app ->
            val actions = app.packs.get<PackActions>()
            val outcomes = app.packs.get<PackOutcomes>()
            command { id ->
                actions.dismissOperation(id)
                outcomes.dismiss(id)
            }
        }
        keys.command(PackKeys.MeasurePack) { app ->
            val packs = app.packs.get<PackRepository>()
            val sizes = app.packs.get<InstanceSizeService>()
            command { id -> installed(id, packs)?.let { sizes.measure(it) } }
        }
        keys.command(PackKeys.DeletePack) { app ->
            val packs = app.packs.get<PackRepository>()
            val actions = app.packs.get<PackActions>()
            val outcomes = app.packs.get<PackOutcomes>()
            command { id -> runOn(id, PackOperationKind.Delete, packs, outcomes, app.coroutineScope) { actions.delete(it).toStatus() } }
        }
        keys.command(PackKeys.PreviewReattach) { app ->
            val packs = app.packs.get<PackRepository>()
            val previews = app.packs.get<ReattachPreviews>()
            command { id -> installed(id, packs)?.let(previews::request) }
        }
        keys.command(PackKeys.ForgetReattachPreview) { app -> command(app.packs.get<ReattachPreviews>()::forget) }
        keys.command(PackKeys.ReattachPack) { app ->
            val packs = app.packs.get<PackRepository>()
            val actions = app.packs.get<PackActions>()
            command { request -> installed(request.packId, packs)?.let { actions.reattach(it, request.confirmation) } }
        }
        // Opened by the system the launcher runs on, which the host answers for every module.
        keys.command(PackKeys.OpenFolder) { app ->
            val packs = app.packs.get<PackRepository>()
            val instances = InstanceFolders.under(AppFiles.found.folder)
            command { id ->
                val pack = installed(id, packs) ?: return@command
                app.findCommand(SystemKeys.OpenFolder)?.run(instances.resolve(pack.instanceDirName).toString())
            }
        }
    }
}

/** The module's own key, in no API: read once by whatever reads the packs first, which sets going what they do by themselves. */
private val Running: SourceKey<Unit> = SourceKey("packs.running", ScopeLevel.App)

/** The module's services, for a key of the packs: whoever reads one finds the recovery, the update pass and the notices under way. */
private val LevelContext.packs: LevelServices
    get() {
        val _ = find(Running)
        return services
    }

/** Starts a pack by its id over the services of [app], to go to a place where one is named, as whoever is signed in at the press. */
private fun launching(app: LevelContext): (String, LaunchTarget?) -> Unit {
    val services = app.packs
    val notices = services.get<LaunchNotices>()
    val packs = services.get<PackRepository>()
    val actions = services.get<PackActions>()
    val providers = { app.find(AccountKeys.Providers)?.state?.value.orEmpty() }
    return { id, target -> launchPack(id, services.find<LaunchSessions>()?.identity ?: LaunchIdentity.Nobody, packs, actions, notices, providers, target) }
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
            actions.install(details.toInstall(version))
        } catch (e: Throwable) {
            // A source's own code may fail to link as well as throw. Neither takes the command down.
            if (e is CancellationException || (e !is Exception && e !is LinkageError)) throw e
            log.warn("Not installing {}: its source '{}' could not be asked", request.packId, request.origin, e)
        }
    }
}

/** [build] of the pack this page describes, as its source's installer takes it. */
internal fun PackDetails.toInstall(build: ProjectBuild): SourceBuild = SourceBuild(
    origin = PackOrigin(origin),
    packId = id,
    title = title,
    key = build.id,
    version = build.versionNumber,
    iconUrl = iconUrl,
    bannerUrl = bannerUrl,
    download = build.download?.let { BuildDownload(it.url, it.sha1, it.size.takeIf { size -> size >= 0 }) },
)
