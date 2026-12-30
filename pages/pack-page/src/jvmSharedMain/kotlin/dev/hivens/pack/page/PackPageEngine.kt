package dev.hivens.pack.page

import dev.hivens.pack.mods.api.OptionalChoices
import dev.hivens.packs.api.RunningPackSource
import java.nio.file.Path
import dev.hivens.app.files.api.AppFiles
import dev.hivens.packs.api.CachedManifestSnapshot
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackWorks
import dev.hivens.catalogue.api.ProjectIcons
import dev.hivens.catalogue.api.ProjectListing
import dev.hivens.catalogue.api.ProjectSources
import dev.hivens.pack.content.ContentKind
import dev.hivens.packs.api.SourcePackWork
import dev.hivens.packs.api.runsOnBy
import androidx.compose.runtime.Composable
import dev.hivens.launch.api.RuntimeChoices
import dev.hivens.launch.api.loader.LoaderMods
import dev.hivens.packs.api.PackRepository
import dev.hivens.core.api.interfaces.ISettingsService
import dev.hivens.packs.api.PackUpdater
import dev.hivens.launch.ProfilerProfileStore
import dev.hivens.pack.scan.InstanceContentScanner
import dev.hivens.launcher.instance.InstanceContentUpdater
import dev.hivens.launch.runtime.loader.LoaderRegistry
import dev.hivens.pack.page.content.ContentIconStore
import dev.hivens.pack.page.content.toProjectKind
import dev.hivens.services.LevelServices
import dev.hivens.services.find
import dev.hivens.services.get
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.services.ScopeLevel
import dev.hivens.scope.SourceKey
import kotlinx.coroutines.CoroutineScope

/**
 * What a pack's page is made from: the engine's packs, launch, builds, content and runtime, the app's scope the work a
 * page starts outlives it on, and the icons resolved for installed files, kept for the life of the app. One for the
 * app, each member taken from the engine, and the updater and the sources from the packs module, the first time the page
 * reads it, so a test stands up only what the part it draws takes.
 */
internal class PackPageEngine(private val services: LevelServices, val appScope: CoroutineScope) {
    val repo: PackRepository by lazy { services.get<PackRepository>() }
    val dataDir: Path by lazy { AppFiles.found.folder }
    val running: RunningPackSource by lazy { services.get<RunningPackSource>() }
    /** Which of the mods a build leaves to the person are on. Null in a build with nothing that keeps it. */
    val optional: OptionalChoices? by lazy { services.find<OptionalChoices>() }
    val updater: PackUpdater by lazy { services.get<PackUpdater>() }
    /** What the source of [pack] does to its packs, or null where the pack has none or it is not loaded. */
    fun workOf(pack: PackInstance): SourcePackWork? = services.find<PackWorks>()?.work(pack.packRef.origin)

    /** What [pack] runs on, as its launch reads it. */
    fun runsOn(pack: PackInstance): CachedManifestSnapshot? = pack.runsOnBy(services.find<PackWorks>())

    /** The pictures of installed files, from the sources of their projects. Null in a build with no catalogue. */
    val projectIcons: ProjectIcons? by lazy { services.find<ProjectIcons>() }
    val profiles: ProfilerProfileStore by lazy { services.get<ProfilerProfileStore>() }
    val settings: ISettingsService by lazy { services.get<ISettingsService>() }
    val runtimes: RuntimeChoices? by lazy { services.find<RuntimeChoices>() }

    /** What [loader] makes of mods on [mcVersion], as it answers now. A build with no launch brings no loader in. */
    fun modsOf(loader: String?, mcVersion: String): LoaderMods = runtimes?.mods(loader, mcVersion) ?: LoaderRegistry().modsFor(loader, mcVersion)

    val scanner: InstanceContentScanner by lazy { services.get<InstanceContentScanner>() }
    val contentUpdater: InstanceContentUpdater by lazy { services.get<InstanceContentUpdater>() }
    /** Where a file of [kind] is looked up and updated from: the source Browse finds that kind in, null where none is brought in. */
    fun projectsOf(kind: ContentKind): ProjectListing? = services.find<ProjectSources>()?.searching(kind.toProjectKind().projectType)?.listing

    val contentIcons: ContentIconStore = ContentIconStore()
}

/** The pack page's own key: what it is made from, read by its parts alone. In no API. */
internal val PackPageEngineSource: SourceKey<PackPageEngine> = SourceKey("pack.page.engine", ScopeLevel.App)

/** What a pack's page is made from, which this module answers where it is brought in. */
@Composable
internal fun packPageEngine(): PackPageEngine =
    checkNotNull(rememberScopedSource(PackPageEngineSource).valueOrNull()) { "a pack's page is drawn where nothing answers ${PackPageEngineSource.id}" }
