package dev.hivens.pack.ui.kit

import androidx.compose.runtime.Composable
import dev.hivens.core.api.interfaces.ISettingsService
import dev.hivens.launcher.instance.InstanceContentUpdater
import dev.hivens.launch.LauncherController
import dev.hivens.launch.RunningPackSource
import dev.hivens.launcher.platform.PlatformPaths
import dev.hivens.launch.api.RuntimeChoices
import dev.hivens.services.LevelServices
import dev.hivens.services.find
import dev.hivens.services.get
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.flowSource
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.services.ScopeLevel
import dev.hivens.scope.SourceKey
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * What the kit's parts are made from: the engine's services the launch control and the guards read, and the
 * launch's own. One for the app, each member taken from the engine the first time a part reads it, so a test stands up only
 * what the part it draws takes.
 */
internal class PackKit(private val services: LevelServices) {
    val paths: PlatformPaths by lazy { services.get<PlatformPaths>() }
    val controller: LauncherController by lazy { services.get<LauncherController>() }
    val settings: ISettingsService by lazy { services.get<ISettingsService>() }
    val contentUpdater: InstanceContentUpdater by lazy { services.get<InstanceContentUpdater>() }
    val running: RunningPackSource by lazy { services.get<RunningPackSource>() }

    /** What a pack can be made to run on, null where the launch is not brought in. */
    val runtimes: RuntimeChoices? get() = services.find<RuntimeChoices>()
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
