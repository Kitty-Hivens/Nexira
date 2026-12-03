package hivens.pack.page

import androidx.compose.runtime.Composable
import hivens.core.api.interfaces.IJavaManager
import hivens.core.api.interfaces.IMirrorPackClient
import hivens.core.api.interfaces.IPackRepository
import hivens.core.api.interfaces.ISettingsService
import hivens.core.launch.InstanceWorkRegistry
import hivens.core.smrt.ModIconResolver
import hivens.core.update.PackUpdateStatusHub
import hivens.core.update.PackUpdater
import hivens.launcher.PackOperationService
import hivens.launcher.ProfilerProfileStore
import hivens.launcher.instance.InstanceContentScanner
import hivens.launcher.instance.InstanceContentUpdater
import hivens.launcher.instance.InstanceSizeService
import hivens.launcher.instance.PackInstanceService
import hivens.launcher.launch.LauncherController
import hivens.launcher.modrinth.ModrinthClient
import hivens.launcher.platform.PlatformPaths
import hivens.launcher.sources.SourceWorks
import hivens.pack.page.content.ContentIconStore
import hivens.services.LevelServices
import hivens.services.get
import hivens.widget.api.rememberScopedSource
import hivens.widget.api.valueOrNull
import hivens.widget.model.ScopeLevel
import hivens.widget.model.SourceKey
import kotlinx.coroutines.CoroutineScope

/**
 * What a pack's page is made from: the engine's packs, launch, builds, content and runtime, the app's scope the work a
 * page starts outlives it on, and the icons resolved for installed files, kept for the life of the app. One for the
 * app, each member taken from the engine the first time the page reads it, so a test stands up only what the part it
 * draws takes.
 */
internal class PackPageEngine(private val services: LevelServices, val appScope: CoroutineScope) {
    val repo: IPackRepository by lazy { services.get<IPackRepository>() }
    val paths: PlatformPaths by lazy { services.get<PlatformPaths>() }
    val controller: LauncherController by lazy { services.get<LauncherController>() }
    val updater: PackUpdater by lazy { services.get<PackUpdater>() }
    val operations: PackOperationService by lazy { services.get<PackOperationService>() }
    val mirror: IMirrorPackClient by lazy { services.get<IMirrorPackClient>() }
    val modIcons: ModIconResolver by lazy { services.get<ModIconResolver>() }
    val hub: PackUpdateStatusHub by lazy { services.get<PackUpdateStatusHub>() }
    val instances: PackInstanceService by lazy { services.get<PackInstanceService>() }
    val sizes: InstanceSizeService by lazy { services.get<InstanceSizeService>() }
    val work: InstanceWorkRegistry by lazy { services.get<InstanceWorkRegistry>() }
    val sources: SourceWorks by lazy { services.get<SourceWorks>() }
    val profiles: ProfilerProfileStore by lazy { services.get<ProfilerProfileStore>() }
    val settings: ISettingsService by lazy { services.get<ISettingsService>() }
    val java: IJavaManager by lazy { services.get<IJavaManager>() }
    val scanner: InstanceContentScanner by lazy { services.get<InstanceContentScanner>() }
    val contentUpdater: InstanceContentUpdater by lazy { services.get<InstanceContentUpdater>() }
    val modrinth: ModrinthClient by lazy { services.get<ModrinthClient>() }
    val contentIcons: ContentIconStore = ContentIconStore()
}

/** The pack page's own key: what it is made from, read by its parts alone. In no API. */
internal val PackPageEngineSource: SourceKey<PackPageEngine> = SourceKey("pack.page.engine", ScopeLevel.App)

/** What a pack's page is made from, which this module answers where it is brought in. */
@Composable
internal fun packPageEngine(): PackPageEngine =
    checkNotNull(rememberScopedSource(PackPageEngineSource).valueOrNull()) { "a pack's page is drawn where nothing answers ${PackPageEngineSource.id}" }
