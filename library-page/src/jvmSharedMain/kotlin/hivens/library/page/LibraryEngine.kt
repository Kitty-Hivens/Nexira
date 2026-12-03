package hivens.library.page

import androidx.compose.runtime.Composable
import hivens.launcher.PackImportService
import hivens.launcher.PackInstallService
import hivens.launcher.imports.LocalPackCreator
import hivens.launcher.platform.PlatformPaths
import hivens.launcher.runtime.RuntimeProvisioner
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
 * What the library is made from: the engine's installs, imports and the maker of a local pack, the versions it offers
 * and the data directory picked files are copied into. One for the app, each member taken from the engine the first time
 * the library reads it.
 */
internal class LibraryEngine(private val services: LevelServices) {
    val imports: PackImportService by lazy { services.get<PackImportService>() }
    val installs: PackInstallService by lazy { services.get<PackInstallService>() }
    val creator: LocalPackCreator by lazy { services.get<LocalPackCreator>() }
    val paths: PlatformPaths by lazy { services.get<PlatformPaths>() }
    val provisioner: RuntimeProvisioner by lazy { services.get<RuntimeProvisioner>() }
}

/** The library's own key: what it is made from, read by its screen alone. In no API. */
internal val LibraryEngineSource: SourceKey<LibraryEngine> = SourceKey("library.page.engine", ScopeLevel.App)

/** Declares [LibraryEngineSource], made over the engine's services the host offers this module. */
internal object LibraryKeys : KeyContribution {
    override val id: String = "library.page.keys"
    override val label: String = "Library"

    override fun declare(keys: ModuleKeys) {
        keys.source(LibraryEngineSource) { app -> flowSource(MutableStateFlow(LibraryEngine(app.services))) }
    }
}

/** What the library is made from, which this module answers where it is brought in. */
@Composable
internal fun libraryEngine(): LibraryEngine =
    checkNotNull(rememberScopedSource(LibraryEngineSource).valueOrNull()) { "the library is drawn where nothing answers ${LibraryEngineSource.id}" }
