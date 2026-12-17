package dev.hivens.ui.widgets.modules

import dev.hivens.accounts.AccountsHost
import dev.hivens.accounts.TwoFactorLaunchGate
import dev.hivens.auth.AccountStore
import dev.hivens.auth.AuthProvider
import dev.hivens.auth.AuthProviderRegistry
import dev.hivens.auth.OfflineAuthProvider
import dev.hivens.http.HttpClientProvider
import dev.hivens.auth.AccountAppearances
import dev.hivens.auth.SkinUploaders
import dev.hivens.auth.smartycraft.SmartyCraftStandings
import dev.hivens.core.security.SslBypassStore
import dev.hivens.launch.IJavaManager
import dev.hivens.transfer.TransferEngine
import dev.hivens.core.api.interfaces.IMirrorPackClient
import dev.hivens.core.api.interfaces.IPackRepository
import dev.hivens.core.api.interfaces.ISettingsService
import dev.hivens.launch.InstanceWorkRegistry
import dev.hivens.core.api.interfaces.ReadingLanguage
import dev.hivens.core.smrt.ModIconResolver
import dev.hivens.core.update.PackUpdateStatusHub
import dev.hivens.core.update.PackUpdater
import dev.hivens.launcher.PackImportService
import dev.hivens.launcher.PackInstallService
import dev.hivens.launcher.PackInstaller
import dev.hivens.launch.ProfilerProfileStore
import dev.hivens.launcher.PackOperationService
import dev.hivens.launcher.cache.CacheFactory
import dev.hivens.launcher.imports.LocalPackCreator
import dev.hivens.launcher.instance.InstallTargets
import dev.hivens.launcher.instance.InstanceContentScanner
import dev.hivens.launcher.instance.InstanceContentUpdater
import dev.hivens.launcher.instance.InstanceSizeService
import dev.hivens.launcher.instance.ModInstaller
import dev.hivens.launcher.instance.PackInstanceService
import dev.hivens.launch.LaunchStates
import dev.hivens.launch.LauncherController
import dev.hivens.launch.RunningPackSource
import dev.hivens.launcher.modrinth.ModrinthClient
import dev.hivens.launcher.mrpack.MrpackInstaller
import dev.hivens.launcher.platform.PlatformPaths
import dev.hivens.launch.runtime.RuntimeProvisioner
import dev.hivens.launch.runtime.loader.LoaderSetups
import dev.hivens.launcher.smrt.ModStraySweep
import dev.hivens.launcher.smrt.SmrtPackClient
import dev.hivens.launcher.sources.PackArtResolver
import dev.hivens.launcher.sources.SourceWorks
import dev.hivens.launcher.update.ApplyJournal
import dev.hivens.launcher.update.PackSnapshotService
import dev.hivens.launcher.update.PackUpdateService
import dev.hivens.packs.PacksHost
import dev.hivens.module.api.BringIn
import dev.hivens.services.ContributedServices
import dev.hivens.services.HostApi
import dev.hivens.widget.api.TakenWords
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.HostFiles
import dev.hivens.widget.api.InterfaceDocument
import dev.hivens.module.api.ModuleList
import dev.hivens.module.api.TakenContributions
import dev.hivens.widget.api.WidgetStates
import dev.hivens.module.api.HostGates
import dev.hivens.ui.host.HandedOver
import dev.hivens.ui.host.LauncherFiles
import dev.hivens.update.module.UpdateHost
import dev.hivens.wardrobe.WardrobeHost
import java.nio.file.Path
import kotlin.reflect.KClass

/**
 * What of its own the host offers every module alike, compiled in or a jar.
 *
 * The launcher's own services used to be handed out under three ids of the host's, `nexira.host.engine`,
 * `nexira.host.auth` and `nexira.host.update`, and a module declared one to be handed what it listed. None of the
 * three was an API: each named a region of the launcher rather than a subject, carried no contract, and stayed at
 * one version for ever because there was nothing for a version to describe. The engine's list alone was
 * thirty-seven concrete classes, which is the shape the root build's boundary rule refuses one layer down.
 *
 * A jar got nothing from them either. What a module sees is the shared set plus the packages of the APIs it
 * declares, and those ids published no packages, so a jar naming one was handed services whose types it could not
 * see and could never have compiled against. Only a module compiled into the launcher could act on one, and such a
 * module already depends on the launcher through the build, which is a stronger gate and an earlier one: a module
 * that cannot name a class cannot ask for it.
 *
 * So the ids are gone and what they listed is here. The real APIs below keep their own: the kernel's document and
 * module list, and each domain API the host answers ([HostDomainApis]), all of which publish packages a jar can see
 * and move a version when their contract does. What a module may reach of the launcher is narrowed by giving those
 * domains APIs of their own, which is #747, not by a list of regions with a frozen version.
 */
internal val HostOffers: List<KClass<*>> = listOf(
    // The words every owner ships, and bringing a compiled module in.
    TakenWords::class,
    BringIn::class,

    // The launcher's own settings, the languages the person reads in, and where its folders are.
    ISettingsService::class,
    ReadingLanguage::class,
    PlatformPaths::class,

    // The packs: the library, an instance's files, installs, updates, snapshots, sources and the launch.
    PacksHost::class,
    // Where the clients of the game are, which the standard skins are read out of.
    WardrobeHost::class,
    LauncherController::class,
    // Where the launch stands, which the launch module's one key reads.
    LaunchStates::class,
    // What a mod loader a module brings is opened with, which the launch hands each of them.
    LoaderSetups::class,
    IPackRepository::class,
    PackInstanceService::class,
    PackInstallService::class,
    PackImportService::class,
    PackOperationService::class,
    PackInstaller::class,
    PackUpdater::class,
    PackUpdateStatusHub::class,
    PackUpdateService::class,
    PackSnapshotService::class,
    ApplyJournal::class,
    MrpackInstaller::class,
    ModStraySweep::class,
    ModInstaller::class,
    InstallTargets::class,
    InstanceContentScanner::class,
    InstanceContentUpdater::class,
    InstanceWorkRegistry::class,
    RunningPackSource::class,
    PackArtResolver::class,
    RuntimeProvisioner::class,
    LocalPackCreator::class,
    ModrinthClient::class,
    IMirrorPackClient::class,
    ModIconResolver::class,
    InstanceSizeService::class,
    SourceWorks::class,
    ProfilerProfileStore::class,
    IJavaManager::class,
    CacheFactory::class,
    SmrtPackClient::class,
    // The public channel's downloads, which the media module fetches what it plays with.
    TransferEngine::class,

    // Who a launch runs as when nobody is signed in. No secret of anybody's, so it is not behind the gate the rest
    // of the sign-in machinery is.
    OfflineAuthProvider::class,
    // The balances and the clans SmartyCraft answered sign-ins with, which its own module publishes.
    SmartyCraftStandings::class,
)

/**
 * What the host offers under an API a module declares: the kernel's document with its widgets' state, which a module
 * that arranges the interface reads and changes, and the kernel's module list, which a module that lets the person
 * manage the modules shows and switches. Each is an API with a version of its own, and a module that does not declare
 * it is handed neither.
 */
internal val HostApiOffers: Map<String, List<KClass<*>>> = mapOf(
    // Everything that acts with a person's credentials, behind the gate a prying jar is held to in
    // JarModuleKeysTest. See HostGates for why this one stays while the engine's id went.
    HostGates.SECRETS to listOf(
        AccountStore::class,
        AuthProvider::class,
        AuthProviderRegistry::class,
        SslBypassStore::class,
        // The SmartyCraft channel, which follows the certificate the person let through, for what a module reads
        // from the SmartyCraft site: the skins and the player pages.
        HttpClientProvider::class,
        SkinUploaders::class,
        AccountAppearances::class,
        AccountsHost::class,
        TwoFactorLaunchGate::class,
    ),
    // Where the launcher's own sets are kept, how files come, and starting it again.
    HostGates.UPDATE to listOf(UpdateHost::class),
    InterfaceDocument.API to listOf(InterfaceDocument::class, WidgetStates::class),
    ModuleList.API to listOf(ModuleList::class),
)

/** Offers [everyone] of the host's own to every module, and [underApis] to the modules depending on each API, through [services]. */
@OptIn(HostApi::class)
internal fun offer(services: ContributedServices, everyone: List<KClass<*>>, underApis: Map<String, List<KClass<*>>> = emptyMap()) {
    everyone.forEach(services::expose)
    underApis.forEach { (api, types) -> services.exposeUnder(api, types) }
}

/**
 * What the launcher offers the modules through [services], the same in the application and in every test that stands
 * the host up: what it offers everyone, [platform] among it, what it offers under its APIs, each module's own files under
 * [dataDir] saved through [save], and the contributions of the kinds each takes, [takenFor] its id. What a module sees
 * of the others follows what it declared it depends on, [compiled] by their declarations and the jars by [jars].
 */
@OptIn(HostApi::class)
internal fun offerAsLauncher(
    services: ContributedServices,
    compiled: List<CompiledModule>,
    jars: () -> WidgetModules.Snapshot,
    dataDir: Path,
    takenFor: (moduleId: String) -> TakenContributions,
    save: (what: String, block: () -> Unit) -> Unit = { _, block -> block() },
    platform: List<KClass<*>> = emptyList(),
) {
    offer(services, HostOffers + platform, HostApiOffers)
    services.see(
        dependsOn  = { moduleId -> dependsOn(compiled, jars(), moduleId) },
        providerOf = { name -> providerOf(compiled, jars(), name) },
    )
    services.handOver(HandedOver)
    services.exposeFor(HostFiles::class) { moduleId -> LauncherFiles(dataDir, moduleId, { services.filesOf(moduleId) }, save) }
    services.exposeFor(TakenContributions::class, takenFor)
}
