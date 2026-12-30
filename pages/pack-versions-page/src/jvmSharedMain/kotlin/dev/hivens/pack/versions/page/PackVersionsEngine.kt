package dev.hivens.pack.versions.page

import java.nio.file.Path
import dev.hivens.app.files.api.AppFiles
import dev.hivens.pack.content.ModRoster
import dev.hivens.packs.api.BuildReader
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackWorks
import dev.hivens.services.find
import androidx.compose.runtime.Composable
import dev.hivens.packs.api.PackRepository
import dev.hivens.catalogue.api.ProjectIcons
import dev.hivens.packs.api.PackUpdater
import dev.hivens.services.LevelServices
import dev.hivens.services.get
import dev.hivens.pack.versions.page.api.PackVersionsPage
import dev.hivens.pages.api.PagesKeys
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.command
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.flowSource
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.services.ScopeLevel
import dev.hivens.scope.SourceKey
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * What the builds of a pack are made from: the packs, the updater that lists their builds, the source the changes between
 * two builds are read of and the pictures of mods. One for the app, each member taken from the
 * engine, the updater and the sources from the packs module and the pictures from the catalogue, the first time the page reads it.
 */
internal class PackVersionsEngine(private val services: LevelServices) {
    val repo: PackRepository by lazy { services.get<PackRepository>() }
    val updater: PackUpdater by lazy { services.get<PackUpdater>() }
    val dataDir: Path by lazy { AppFiles.found.folder }
    val roster: ModRoster by lazy { services.get<ModRoster>() }
    /** What reads the builds of [pack], or null where its source says no more than which there are. */
    fun readerOf(pack: PackInstance): BuildReader? = services.find<PackWorks>()?.work(pack.packRef.origin)?.contents

    /** The pictures of what a build holds, from the sources of the projects. Null in a build with no catalogue. */
    val projectIcons: ProjectIcons? by lazy { services.find<ProjectIcons>() }
}

/** The builds page's own key: what it is made from, read by its screen alone. In no API. */
internal val PackVersionsEngineSource: SourceKey<PackVersionsEngine> = SourceKey("pack.versions.page.engine", ScopeLevel.App)

/** Declares [PackVersionsEngineSource], made over the engine's services the host offers this module, and the command that shows the page. */
internal object PackVersionsKeys : KeyContribution {
    override val id: String = "pack.versions.page.keys"
    override val label: String = "Pack versions"

    override fun declare(keys: ModuleKeys) {
        keys.source(PackVersionsEngineSource) { app -> flowSource(MutableStateFlow(PackVersionsEngine(app.services))) }
        keys.command(PackVersionsPage.Open) { composition -> command { id -> composition.findCommand(PagesKeys.Show)?.run(PackVersionsPage.show(id)) } }
    }
}

/** What the builds page is made from, which this module answers where it is brought in. */
@Composable
internal fun packVersionsEngine(): PackVersionsEngine =
    checkNotNull(rememberScopedSource(PackVersionsEngineSource).valueOrNull()) { "the builds page is drawn where nothing answers ${PackVersionsEngineSource.id}" }
