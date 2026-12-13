package dev.hivens.ui

import dev.hivens.ui.widgets.modules.WidgetModules
import dev.hivens.ui.widgets.modules.offerAsLauncher
import dev.hivens.module.api.CompiledModule
import dev.hivens.services.ContributedServices
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.TakenContribution
import dev.hivens.module.api.TakenContributions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.nio.file.Files
import java.nio.file.Path

/**
 * The modules' services as the launcher offers them, for a test that stands the host up: what [compiled] and the jars
 * [jars] answers see follows what each declared it depends on, its files are under [dataDir], and [taken] answers the
 * contributions each is handed.
 */
internal fun launcherServices(
    compiled: List<CompiledModule>,
    dataDir: Path = Files.createTempDirectory("launcher-services"),
    jars: () -> WidgetModules.Snapshot = { ModuleAppLevel.noJars() },
    taken: (moduleId: String) -> TakenContributions = { NoContributions },
): ContributedServices = ContributedServices().also { offerAsLauncher(it, compiled, jars, dataDir, taken) }

/** No contribution of any kind. */
internal object NoContributions : TakenContributions {
    override val all: StateFlow<List<TakenContribution<ModuleContribution>>> = MutableStateFlow(emptyList())
}
