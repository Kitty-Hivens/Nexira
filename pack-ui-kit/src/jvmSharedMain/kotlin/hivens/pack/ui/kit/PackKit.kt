package hivens.pack.ui.kit

import androidx.compose.runtime.Composable
import hivens.core.api.interfaces.IPackRepository
import hivens.core.api.interfaces.ISettingsService
import hivens.core.launch.InstanceWorkRegistry
import hivens.launcher.PackOperationService
import hivens.launcher.instance.InstanceContentUpdater
import hivens.launcher.launch.LauncherController
import hivens.launcher.launch.RunningPackSource
import hivens.launcher.platform.PlatformPaths
import hivens.launcher.runtime.RuntimeProvisioner
import hivens.launcher.sources.PackArtResolver
import hivens.services.LevelServices
import hivens.services.get
import hivens.widget.api.KeyContribution
import hivens.widget.api.ModuleKeys
import hivens.widget.api.flowSource
import hivens.widget.api.rememberScopedSource
import hivens.widget.api.valueOrNull
import hivens.widget.model.ScopeLevel
import hivens.widget.model.SourceKey
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * What the kit's parts are made from: the engine's services the launch control, the guards and the pictures of packs
 * read. One for the app, each member taken from the engine the first time a part reads it, so a test stands up only
 * what the part it draws takes.
 */
internal class PackKit(private val services: LevelServices) {
    val repo: IPackRepository by lazy { services.get<IPackRepository>() }
    val paths: PlatformPaths by lazy { services.get<PlatformPaths>() }
    val controller: LauncherController by lazy { services.get<LauncherController>() }
    val settings: ISettingsService by lazy { services.get<ISettingsService>() }
    val operations: PackOperationService by lazy { services.get<PackOperationService>() }
    val contentUpdater: InstanceContentUpdater by lazy { services.get<InstanceContentUpdater>() }
    val work: InstanceWorkRegistry by lazy { services.get<InstanceWorkRegistry>() }
    val running: RunningPackSource by lazy { services.get<RunningPackSource>() }
    val art: PackArtResolver by lazy { services.get<PackArtResolver>() }
    val provisioner: RuntimeProvisioner by lazy { services.get<RuntimeProvisioner>() }
}

/** The kit's own key: what its parts are made from, read by them alone. In no API. */
internal val PackKitSource: SourceKey<PackKit> = SourceKey("pack.ui.kit.engine", ScopeLevel.App)

/** Declares [PackKitSource], made over the engine's services the host offers this module. */
internal object PackKitKeys : KeyContribution {
    override val id: String = "pack.ui.kit.keys"
    override val label: String = "Pack kit"

    override fun declare(keys: ModuleKeys) {
        keys.source(PackKitSource) { app -> flowSource(MutableStateFlow(PackKit(app.services))) }
    }
}

/** What the kit's parts are made from, which this module answers where it is brought in. */
@Composable
internal fun packKit(): PackKit =
    checkNotNull(rememberScopedSource(PackKitSource).valueOrNull()) { "the pack kit is drawn where nothing answers ${PackKitSource.id}" }
