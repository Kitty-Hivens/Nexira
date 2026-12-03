package hivens.pack.versions.page

import androidx.compose.runtime.Composable
import hivens.core.api.interfaces.IMirrorPackClient
import hivens.core.api.interfaces.IPackRepository
import hivens.core.smrt.ModIconResolver
import hivens.core.update.PackUpdateStatusHub
import hivens.core.update.PackUpdater
import hivens.launcher.PackOperationService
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
 * What the builds of a pack are made from: the packs, the updater and its statuses, the mirror the changes between two
 * builds are read off, the pictures of mods and the operations on packs. One for the app, each member taken from the
 * engine the first time the page reads it.
 */
internal class PackVersionsEngine(private val services: LevelServices) {
    val repo: IPackRepository by lazy { services.get<IPackRepository>() }
    val updater: PackUpdater by lazy { services.get<PackUpdater>() }
    val mirror: IMirrorPackClient by lazy { services.get<IMirrorPackClient>() }
    val modIcons: ModIconResolver by lazy { services.get<ModIconResolver>() }
    val hub: PackUpdateStatusHub by lazy { services.get<PackUpdateStatusHub>() }
    val operations: PackOperationService by lazy { services.get<PackOperationService>() }
}

/** The builds page's own key: what it is made from, read by its screen alone. In no API. */
internal val PackVersionsEngineSource: SourceKey<PackVersionsEngine> = SourceKey("pack.versions.page.engine", ScopeLevel.App)

/** Declares [PackVersionsEngineSource], made over the engine's services the host offers this module. */
internal object PackVersionsKeys : KeyContribution {
    override val id: String = "pack.versions.page.keys"
    override val label: String = "Pack versions"

    override fun declare(keys: ModuleKeys) {
        keys.source(PackVersionsEngineSource) { app -> flowSource(MutableStateFlow(PackVersionsEngine(app.services))) }
    }
}

/** What the builds page is made from, which this module answers where it is brought in. */
@Composable
internal fun packVersionsEngine(): PackVersionsEngine =
    checkNotNull(rememberScopedSource(PackVersionsEngineSource).valueOrNull()) { "the builds page is drawn where nothing answers ${PackVersionsEngineSource.id}" }
