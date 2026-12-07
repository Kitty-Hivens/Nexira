package dev.hivens.ui.widgets.modules

import dev.hivens.accounts.AccountsHost
import dev.hivens.accounts.TwoFactorLaunchGate
import dev.hivens.auth.AccountStore
import dev.hivens.auth.AuthProvider
import dev.hivens.auth.AuthProviderRegistry
import dev.hivens.auth.OfflineAuthProvider
import dev.hivens.http.HttpClientProvider
import dev.hivens.core.api.SkinRepository
import dev.hivens.core.security.SslBypassStore
import dev.hivens.core.api.interfaces.IJavaManager
import dev.hivens.transfer.TransferEngine
import dev.hivens.core.api.interfaces.IMirrorPackClient
import dev.hivens.core.api.interfaces.IPackRepository
import dev.hivens.core.api.interfaces.ISettingsService
import dev.hivens.core.launch.InstanceWorkRegistry
import dev.hivens.core.api.interfaces.ReadingLanguage
import dev.hivens.core.smrt.ModIconResolver
import dev.hivens.core.update.PackUpdateStatusHub
import dev.hivens.core.update.PackUpdater
import dev.hivens.launcher.PackImportService
import dev.hivens.launcher.PackInstallService
import dev.hivens.launcher.PackInstaller
import dev.hivens.launcher.ProfilerProfileStore
import dev.hivens.launcher.PackOperationService
import dev.hivens.launcher.cache.CacheFactory
import dev.hivens.launcher.imports.LocalPackCreator
import dev.hivens.launcher.instance.InstallTargets
import dev.hivens.launcher.instance.InstanceContentScanner
import dev.hivens.launcher.instance.InstanceContentUpdater
import dev.hivens.launcher.instance.InstanceSizeService
import dev.hivens.launcher.instance.ModInstaller
import dev.hivens.launcher.instance.PackInstanceService
import dev.hivens.launcher.launch.LauncherController
import dev.hivens.launcher.launch.RunningPackSource
import dev.hivens.launcher.modrinth.ModrinthClient
import dev.hivens.launcher.mrpack.MrpackInstaller
import dev.hivens.launcher.platform.PlatformPaths
import dev.hivens.launcher.runtime.RuntimeProvisioner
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
import dev.hivens.module.api.HostApis
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.HostFiles
import dev.hivens.widget.api.InterfaceDocument
import dev.hivens.module.api.ModuleList
import dev.hivens.module.api.TakenContributions
import dev.hivens.widget.api.WidgetStates
import dev.hivens.ui.host.HandedOver
import dev.hivens.ui.host.LauncherFiles
import dev.hivens.update.module.UpdateHost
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
    ),
    HostApis.AUTH to listOf(
        AccountStore::class,
        AuthProvider::class,
        AuthProviderRegistry::class,
        // Who a launch runs as when nobody is signed in. It was offered with the engine, which made a module
        // that only wanted the offline name depend on the whole backend to get it.
        OfflineAuthProvider::class,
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
