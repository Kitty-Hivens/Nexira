package dev.hivens.pack.versions.page

import androidx.compose.runtime.Composable
import dev.hivens.core.api.interfaces.IMirrorPackClient
import dev.hivens.core.api.interfaces.IPackRepository
import dev.hivens.core.smrt.ModIconResolver
import dev.hivens.core.update.PackUpdateStatusHub
import dev.hivens.core.update.PackUpdater
import dev.hivens.launcher.PackOperationService
import dev.hivens.services.LevelServices
import dev.hivens.services.get
import dev.hivens.widget.api.KeyContribution
import dev.hivens.widget.api.ModuleKeys
import dev.hivens.widget.api.flowSource
import dev.hivens.widget.api.rememberScopedSource
import dev.hivens.widget.api.valueOrNull
import dev.hivens.widget.model.ScopeLevel
import dev.hivens.widget.model.SourceKey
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
