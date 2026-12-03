package dev.hivens.pack.page

import androidx.compose.runtime.Composable
import dev.hivens.core.api.interfaces.IJavaManager
import dev.hivens.core.api.interfaces.IMirrorPackClient
import dev.hivens.core.api.interfaces.IPackRepository
import dev.hivens.core.api.interfaces.ISettingsService
import dev.hivens.core.launch.InstanceWorkRegistry
import dev.hivens.core.smrt.ModIconResolver
import dev.hivens.core.update.PackUpdateStatusHub
import dev.hivens.core.update.PackUpdater
import dev.hivens.launcher.PackOperationService
import dev.hivens.launcher.ProfilerProfileStore
import dev.hivens.launcher.instance.InstanceContentScanner
import dev.hivens.launcher.instance.InstanceContentUpdater
import dev.hivens.launcher.instance.InstanceSizeService
import dev.hivens.launcher.instance.PackInstanceService
import dev.hivens.launcher.launch.LauncherController
import dev.hivens.launcher.modrinth.ModrinthClient
import dev.hivens.launcher.platform.PlatformPaths
import dev.hivens.launcher.sources.SourceWorks
import dev.hivens.pack.page.content.ContentIconStore
import dev.hivens.services.LevelServices
import dev.hivens.services.get
import dev.hivens.widget.api.rememberScopedSource
import dev.hivens.widget.api.valueOrNull
import dev.hivens.widget.model.ScopeLevel
import dev.hivens.widget.model.SourceKey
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
