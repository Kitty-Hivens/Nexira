package dev.hivens.worlds

import dev.hivens.app.files.api.AppFiles
import dev.hivens.app.files.api.AppFilesApi
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.packs.api.InstanceFolders
import dev.hivens.packs.api.PackKeys
import dev.hivens.packs.api.PackView
import dev.hivens.packs.api.PacksApi
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.LevelContext
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.SourceKey
import dev.hivens.scope.command
import dev.hivens.scope.flowSource
import dev.hivens.scope.service
import dev.hivens.services.ScopeLevel
import dev.hivens.services.get
import dev.hivens.worlds.api.WorldsApi
import dev.hivens.worlds.api.WorldsKeys
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.nio.file.Path

/** The worlds and the servers of the installed packs, read from the files the game keeps, and who plays on a server when somebody asks. */
object WorldsModule : CompiledModule {
    override val id: String = WorldsApi.ID
    override val name: String = "worlds.name"
    override val strings: ModuleStrings = ModuleStrings.resources(WorldsModule::class.java, WorldsApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(WorldsApi.ID to WorldsApi.VERSION)

    // Which packs there are and when a game of one ends.
    override val requires: Map<String, ApiVersion> = mapOf(PacksApi.ID to PacksApi.VERSION)

    // Where the packs' folders are, which a phone's application answers itself with no module for it.
    override val uses: Map<String, ApiVersion> = mapOf(AppFilesApi.ID to AppFilesApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(WorldsKeysContribution)
}

object WorldsKeysContribution : KeyContribution {
    override val id: String = "worlds.keys"
    override val label: String = "Worlds"

    override fun declare(keys: ModuleKeys) {
        // A key and not a service: it is made from the packs' keys, which a service is not given.
        keys.source(Book) { app -> flowSource(MutableStateFlow(app.book())) }
        keys.source(WorldsKeys.Packs, sample = { emptyMap() }) { app -> flowSource(app.find(Book)?.state?.value?.packs ?: MutableStateFlow(emptyMap())) }
        keys.command(WorldsKeys.Read) { app -> command { id -> app.find(Book)?.state?.value?.read(id) } }
        keys.service(ScopeLevel.App) { context -> ServerStatuses(context.coroutineScope) }
        keys.source(WorldsKeys.Statuses, sample = { emptyMap() }) { app -> flowSource(app.services.get<ServerStatuses>().all) }
        keys.command(WorldsKeys.Ask) { app -> command { addresses -> app.services.get<ServerStatuses>().ask(addresses) } }
    }
}

/** The module's own key, in no API. */
private val Book: SourceKey<WorldsBook> = SourceKey("worlds.book", ScopeLevel.App)

private fun LevelContext.book(): WorldsBook {
    val library = checkNotNull(find(PackKeys.Library)) { "the packs module answers no ${PackKeys.LIBRARY_ID}" }.state
    val data = AppFiles.found.folder
    fun folders(packs: List<PackView>): Map<String, Path> = packs.associate { it.id to InstanceFolders.of(data, it.folder) }
    return WorldsBook(
        folders = library.map(::folders).stateIn(coroutineScope, SharingStarted.Eagerly, folders(library.value)),
        launches = find(PackKeys.Launches)?.state ?: emptyFlow(),
        scope = coroutineScope,
    )
}
