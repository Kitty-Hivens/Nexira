package hivens.ui.widgets.modules

import hivens.accounts.AccountsHost
import hivens.accounts.TwoFactorLaunchGate
import hivens.auth.AccountStore
import hivens.auth.AuthProvider
import hivens.auth.AuthProviderRegistry
import hivens.auth.OfflineAuthProvider
import hivens.core.api.HttpClientProvider
import hivens.core.api.SkinRepository
import hivens.core.security.SslBypassStore
import hivens.core.api.interfaces.IJavaManager
import hivens.core.net.TransferEngine
import hivens.core.api.interfaces.IMirrorPackClient
import hivens.core.api.interfaces.IPackRepository
import hivens.core.api.interfaces.ISettingsService
import hivens.core.launch.InstanceWorkRegistry
import hivens.core.api.interfaces.ReadingLanguage
import hivens.core.smrt.ModIconResolver
import hivens.core.update.PackUpdateStatusHub
import hivens.core.update.PackUpdater
import hivens.launcher.PackImportService
import hivens.launcher.PackInstallService
import hivens.launcher.PackInstaller
import hivens.launcher.ProfilerProfileStore
import hivens.launcher.PackOperationService
import hivens.launcher.cache.CacheFactory
import hivens.launcher.imports.LocalPackCreator
import hivens.launcher.instance.InstallTargets
import hivens.launcher.instance.InstanceContentScanner
import hivens.launcher.instance.InstanceContentUpdater
import hivens.launcher.instance.InstanceSizeService
import hivens.launcher.instance.ModInstaller
import hivens.launcher.instance.PackInstanceService
import hivens.launcher.launch.LauncherController
import hivens.launcher.launch.RunningPackSource
import hivens.launcher.modrinth.ModrinthClient
import hivens.launcher.mrpack.MrpackInstaller
import hivens.launcher.platform.PlatformPaths
import hivens.launcher.runtime.RuntimeProvisioner
import hivens.launcher.smrt.ModStraySweep
import hivens.launcher.smrt.SmrtPackClient
import hivens.launcher.sources.PackArtResolver
import hivens.launcher.sources.SourceWorks
import hivens.launcher.update.ApplyJournal
import hivens.launcher.update.PackSnapshotService
import hivens.launcher.update.PackUpdateService
import hivens.packs.PacksHost
import hivens.widget.api.BringIn
import hivens.services.ContributedServices
import hivens.services.HostApi
import hivens.widget.api.TakenWords
import hivens.core.api.HostApis
import hivens.widget.model.ApiVersion
import hivens.widget.api.CompiledModule
import hivens.widget.api.HostFiles
import hivens.widget.api.InterfaceDocument
import hivens.widget.api.ModuleList
import hivens.widget.api.TakenContributions
import hivens.widget.api.WidgetStates
import hivens.ui.host.HandedOver
import hivens.ui.host.LauncherFiles
import hivens.update.module.UpdateHost
import java.nio.file.Path
import kotlin.reflect.KClass

/** What of its own the host offers every module alike, compiled in or a jar: the words every owner ships, and bringing a compiled module in. */
internal val HostOffers: List<KClass<*>> = listOf(
    TakenWords::class,
    BringIn::class,
)

/** The version every API of the launcher's own is at. */
internal val HostApiVersion: ApiVersion = ApiVersion(1, 0)

/** The version each API the host offers under is at: the launcher's own at [HostApiVersion], the kernel's at its own. */
internal val HostApiVersions: Map<String, ApiVersion>
    get() = HostApiOffers.keys.associateWith { api -> KernelApis[api] ?: HostApiVersion }

/**
 * What of its own the host offers under each of its APIs ([HostApis]), to the modules that declare they depend on it:
 * the engine's services the modules build packs, installs and sources on, the sign-in machinery with the credentials
 * it keeps and the SmartyCraft channel its requests and the skins go over, what the launcher's own update needs of the host, the kernel's document with its widgets' state, which a module that arranges the interface reads and
 * changes, and the kernel's module list, which a module that lets the person manage the modules shows and switches.
 */
internal val HostApiOffers: Map<String, List<KClass<*>>> = mapOf(
    HostApis.ENGINE to listOf(
        ISettingsService::class,
        ReadingLanguage::class,
        PlatformPaths::class,
        PacksHost::class,
        LauncherController::class,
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
        // The public channel's downloads, which the media module fetches what it plays with.
        TransferEngine::class,
        SmrtPackClient::class,
        OfflineAuthProvider::class,
    ),
    HostApis.AUTH to listOf(
        AccountStore::class,
        AuthProvider::class,
        AuthProviderRegistry::class,
        SslBypassStore::class,
        // The SmartyCraft channel, which follows the certificate the person let through, for what a module reads from
        // the SmartyCraft site: the skins and the player pages.
        HttpClientProvider::class,
        SkinRepository::class,
        AccountsHost::class,
        TwoFactorLaunchGate::class,
    ),
    HostApis.UPDATE to listOf(UpdateHost::class),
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
