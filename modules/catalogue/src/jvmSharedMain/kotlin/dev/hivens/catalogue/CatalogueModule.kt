package dev.hivens.catalogue

import dev.hivens.packs.api.PackWorks
import dev.hivens.packs.api.PackOrigin
import dev.hivens.app.files.api.AppFilesApi
import dev.hivens.app.files.api.AppFiles
import dev.hivens.cache.CacheConfig
import dev.hivens.packs.api.InstanceFolders
import dev.hivens.packs.api.PackKeys
import dev.hivens.packs.api.PacksApi
import dev.hivens.catalogue.api.BrowseSort
import dev.hivens.catalogue.api.BrowseView
import dev.hivens.catalogue.api.CatalogueApi
import dev.hivens.catalogue.api.CatalogueKeys
import dev.hivens.catalogue.api.CatalogueTags
import dev.hivens.catalogue.api.GameVersionGroup
import dev.hivens.catalogue.api.OpenProject
import dev.hivens.catalogue.api.PackSourceContribution
import dev.hivens.catalogue.api.PackSources
import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.catalogue.api.ProjectBuilds
import dev.hivens.catalogue.api.ProjectHit
import dev.hivens.catalogue.api.ProjectIcons
import dev.hivens.catalogue.api.ProjectLink
import dev.hivens.catalogue.api.ProjectLinkKind
import dev.hivens.catalogue.api.ProjectPageView
import dev.hivens.catalogue.api.ProjectRef
import dev.hivens.catalogue.api.ProjectSourceContribution
import dev.hivens.catalogue.api.ProjectSources
import dev.hivens.catalogue.api.ProjectTarget
import dev.hivens.catalogue.api.SearchFilter
import dev.hivens.catalogue.api.SearchResults
import dev.hivens.catalogue.api.SearchStatus
import dev.hivens.packs.api.PackRepository
import dev.hivens.packs.api.PackInstance
import dev.hivens.launch.api.LaunchApi
import dev.hivens.launch.api.RuntimeChoices
import dev.hivens.launch.api.loader.LoaderMods
import dev.hivens.launch.runtime.loader.LoaderRegistry
import dev.hivens.launcher.cache.CacheFactory
import dev.hivens.launcher.cache.FileHashes
import dev.hivens.launcher.instance.ContentDestination
import dev.hivens.launcher.instance.InstallTargets
import dev.hivens.pack.scan.InstanceContentScanner
import dev.hivens.launcher.instance.ModInstaller
import dev.hivens.launcher.instance.chooseBuild
import dev.hivens.module.api.CompiledModule
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.LevelContext
import dev.hivens.services.LevelServices
import dev.hivens.module.api.ModuleContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.module.api.ModuleStrings
import dev.hivens.module.api.TakenContributions
import dev.hivens.scope.command
import dev.hivens.services.find
import dev.hivens.scope.flowSource
import dev.hivens.services.get
import dev.hivens.scope.service
import dev.hivens.module.ApiVersion
import dev.hivens.services.ScopeLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.builtins.serializer
import org.slf4j.LoggerFactory
import java.nio.file.Path

/**
 * The catalogue module as the application carries it: compiled in.
 */
object CatalogueModule : CompiledModule {
    override val id: String = CatalogueApi.ID
    override val name: String = NAME
    override val strings: ModuleStrings = ModuleStrings.resources(CatalogueModule::class.java, CatalogueApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(CatalogueApi.ID to CatalogueApi.VERSION)

    // The record an install answers with, which the packs API publishes. Used and not required: a build
    // that carries no packs module lists packs all the same and installs nothing. The launch answers what a loader
    // makes of mods, and without it each loader runs the builds made for it.
    override val uses: Map<String, ApiVersion> = mapOf(
        AppFilesApi.ID to AppFilesApi.VERSION,
        PacksApi.ID to PacksApi.VERSION,
        LaunchApi.ID to LaunchApi.VERSION,
    )

    // The sources: every module, compiled in or a jar, brings its own as one of these.
    override val contributionKinds: List<Class<out ModuleContribution>> = listOf(PackSourceContribution::class.java, ProjectSourceContribution::class.java)
    override val contributions: List<ModuleContribution> = listOf(CatalogueKeysContribution)

    private const val NAME = "catalogue.name"
}

/** The app's work an install runs on, so it outlives the window and the screen that started it. */
class CatalogueWork(val scope: CoroutineScope)

/**
 * Every key in [CatalogueKeys], answered over the sources the modules brought in and the
 * launcher's engine, and the services behind them: the sources, the lists the filters
 * are built from, what searches have shown and what the pages visited were called for
 * the app, what Browse searches, its results, the rail's project and the install that
 * asks where for each window, and a project, a build and a pack page for each page.
 *
 * The sources are the [PackSourceContribution] and [ProjectSourceContribution]
 * contributions the host hands over through [TakenContributions], each opened with the
 * services its own module sees, and handed to every module as [PackSources] and [ProjectSources], the packs
 * module's installs and the pack page's updates among them. The engine's services are what the host offers every
 * module alike.
 */
object CatalogueKeysContribution : KeyContribution {
    override val id: String = "catalogue.keys"
    override val label: String = "Catalogue"

    override fun declare(keys: ModuleKeys) {
        // ── App ─────────────────────────────────────────────────────────
        keys.service(ScopeLevel.App) { context -> CatalogueWork(context.coroutineScope) }
        keys.service(ScopeLevel.App) { context ->
            // A host that hands over no contributions has no sources, and the catalogue lists nothing.
            val contributions = context.services.find<TakenContributions>()
            SourceShelf(
                taken = contributions?.all ?: MutableStateFlow(emptyList()),
                scope = context.coroutineScope,
                compiledIn = contributions?.compiledIn.orEmpty(),
            )
        }
        // The sources as an install reaches them: the ones the shelf took, opened once.
        keys.service(ScopeLevel.App) { context -> context.services.get<SourceShelf>() as PackSources }
        keys.service(ScopeLevel.App) { context -> context.services.get<SourceShelf>() as ProjectSources }
        // A picture can change, so it is asked for again after a week, behind the one already shown.
        keys.service<ProjectIcons>(ScopeLevel.App) { context ->
            val caches = context.services.get<CacheFactory>()
            fun kept(name: String) = caches.create(name, String.serializer(), CacheConfig(ttlMs = 7 * 24 * 60 * 60_000L, maxEntries = 2048))
            SourceIcons(
                sources = context.services.get<SourceShelf>(),
                hashOf = context.services.get<FileHashes>()::sha1,
                byFile = kept("mod-icon-by-hash"),
                byProject = kept("mod-icon-by-project"),
            )
        }
        keys.service(ScopeLevel.App) { context ->
            val shelf = context.services.get<SourceShelf>()
            CatalogueTagsService(read = { shelf.anySearched()?.tags() }, scope = context.coroutineScope)
        }
        keys.service(ScopeLevel.App) { context ->
            val shelf = context.services.get<SourceShelf>()
            GameVersionList { shelf.anySearched()?.gameVersions().orEmpty() }
        }
        keys.service(ScopeLevel.App) { _ -> PackSnapshots() }
        keys.service(ScopeLevel.App) { _ -> ProjectSnapshots() }
        keys.service(ScopeLevel.App) { _ -> PageNames() }
        keys.service(ScopeLevel.App) { _ -> Listed() }
        keys.service(ScopeLevel.App) { context ->
            val shelf = context.services.get<SourceShelf>()
            PageWarming(
                packSource = shelf::pack,
                packs = context.services.get<PackSnapshots>(),
                readProject = { ref -> shelf.projects(ref.source)?.project(ref.id) },
                scope = context.services.get<CatalogueWork>().scope,
            )
        }

        // ── Window ──────────────────────────────────────────────────────
        keys.service(ScopeLevel.Window) { context ->
            val host = context.services
            BrowseState(
                sources = context.services.get<SourceShelf>().views,
                packs = host.get<PackRepository>(),
                instancesDir = host.instancesDir(),
                scope = context.coroutineScope,
                buildsFor = host::buildsFor,
                keepsMods = host::keepsMods,
            )
        }
        keys.service(ScopeLevel.Window) { context ->
            val host = context.services
            val shelf = context.services.get<SourceShelf>()
            SearchService(
                browse = context.services.get<BrowseState>(),
                catalogueFor = shelf::pack,
                projects = ShelfProjects(shelf, host),
                packSnapshots = context.services.get<PackSnapshots>(),
                projectSnapshots = context.services.get<ProjectSnapshots>(),
                scope = context.coroutineScope,
                work = context.services.get<CatalogueWork>().scope,
                sourceGeneration = shelf.generation,
                listed = context.services.get<Listed>(),
            )
        }
        keys.service(ScopeLevel.Window) { context -> OpenProjects(context.services.get<PageNames>()) }
        keys.service(ScopeLevel.Window) { context ->
            InstallChoices(EngineInstallWork(context.services), context.coroutineScope, context.services.get<CatalogueWork>().scope)
        }

        // ── Page ────────────────────────────────────────────────────────
        keys.service(ScopeLevel.Page) { context ->
            val host = context.services
            val packs = host.get<PackRepository>()
            ProjectPageModel(
                sources = context.services.get<SourceShelf>(),
                packOf = { id -> packs.get(id) },
                instancesDir = host.instancesDir(),
                scanner = host.find<InstanceContentScanner>(),
                open = context.services.get<OpenProjects>(),
                versionTags = context.services.get<GameVersionList>(),
                scope = context.coroutineScope,
                work = context.services.get<CatalogueWork>().scope,
                pageInstall = host.find<ModInstaller>()?.let(::InstallerPageInstall),
                listedAs = context.services.get<Listed>().let { listed -> { ref -> listed.of(ref.source, ref.id) } },
                modsOf = host::modsOf,
            )
        }
        keys.service(ScopeLevel.Page) { context ->
            BuildPageModel(context.services.get<ProjectPageModel>(), context.coroutineScope)
        }
        keys.service(ScopeLevel.Page) { context ->
            val tags = context.services.get<CatalogueTagsService>()
            val shelf = context.services.get<SourceShelf>()
            PackPageModel(
                catalogueFor = shelf::pack,
                snapshots = context.services.get<PackSnapshots>(),
                open = context.services.get<OpenProjects>(),
                tags = tags.tags,
                ensureTags = tags::ensure,
                scope = context.coroutineScope,
                sourceGeneration = shelf.generation,
                listedAs = context.services.get<Listed>()::of,
            )
        }

        // ── Sources ─────────────────────────────────────────────────────
        keys.source(CatalogueKeys.Tags, sample = { CatalogueTags() }) { app -> flowSource(app.services.get<CatalogueTagsService>().tags) }
        keys.source(CatalogueKeys.Sources, sample = { emptyList() }) { app -> flowSource(app.services.get<SourceShelf>().views) }
        keys.source(CatalogueKeys.Browse, sample = { BrowseView() }) { window -> flowSource(window.services.get<BrowseState>().view) }
        keys.source(CatalogueKeys.Results, sample = ::sampleResults) { window -> flowSource(window.services.get<SearchService>().results) }
        keys.source(CatalogueKeys.OpenProject, sample = ::sampleOpenProject) { window -> flowSource(window.services.get<OpenProjects>().open) }
        keys.source(CatalogueKeys.Names, sample = { emptyMap() }) { app -> flowSource(app.services.get<PageNames>().names) }
        keys.source(CatalogueKeys.InstallChoice, sample = { null }) { window -> flowSource(window.services.get<InstallChoices>().view) }
        keys.source(CatalogueKeys.ProjectPage, sample = ::sampleProjectPage) { page -> flowSource(page.services.get<ProjectPageModel>().view) }
        keys.source(CatalogueKeys.BuildPage, sample = { null }) { page -> flowSource(page.services.get<BuildPageModel>().view) }
        keys.source(CatalogueKeys.PackPage, sample = { null }) { page -> flowSource(page.services.get<PackPageModel>().view) }

        // ── Commands ────────────────────────────────────────────────────
        keys.command(CatalogueKeys.LoadTags) { app ->
            val tags = app.services.get<CatalogueTagsService>()
            command { tags.ensure() }
        }
        keys.command(CatalogueKeys.WarmPack) { app -> command(app.services.get<PageWarming>()::pack) }
        keys.command(CatalogueKeys.WarmProject) { app -> command(app.services.get<PageWarming>()::project) }
        keys.command(CatalogueKeys.SetKind) { window -> command(window.browse()::setKind) }
        keys.command(CatalogueKeys.SetOrigin) { window -> command(window.browse()::setOrigin) }
        keys.command(CatalogueKeys.SetQuery) { window -> command(window.browse()::setQuery) }
        keys.command(CatalogueKeys.SetSort) { window -> command(window.browse()::setSort) }
        keys.command(CatalogueKeys.SetTarget) { window -> command(window.browse()::setTarget) }
        keys.command(CatalogueKeys.Aim) { window -> command(window.browse()::aimAt) }
        keys.command(CatalogueKeys.ToggleFilter) { window -> command(window.browse()::toggle) }
        keys.command(CatalogueKeys.ExcludeFilter) { window -> command(window.browse()::toggleExclude) }
        keys.command(CatalogueKeys.RemoveFilter) { window -> command(window.browse()::remove) }
        keys.command(CatalogueKeys.ClearFilters) { window -> command(window.browse()::clear) }
        keys.command(CatalogueKeys.SearchFor) { window -> command(window.browse()::searchFor) }
        keys.command(CatalogueKeys.Unlock) { window -> command(window.browse()::unlock) }
        keys.command(CatalogueKeys.Relock) { window -> command(window.browse()::relock) }
        keys.command(CatalogueKeys.SetHideInstalled) { window -> command(window.browse()::setHideInstalled) }
        keys.command(CatalogueKeys.SetSourceOption) { window -> command(window.browse()::setSourceOption) }
        keys.command(CatalogueKeys.ToggleHideInstalled) { window ->
            val browse = window.browse()
            command { browse.toggleHideInstalled() }
        }
        keys.command(CatalogueKeys.ToggleSourceOption) { window -> command(window.browse()::toggleSourceOption) }
        keys.command(CatalogueKeys.MoreResults) { window ->
            val search = window.services.get<SearchService>()
            command { search.more() }
        }
        keys.command(CatalogueKeys.RetryResults) { window ->
            val search = window.services.get<SearchService>()
            command { search.retry() }
        }
        keys.command(CatalogueKeys.ShowResults) { window -> command(window.services.get<SearchService>()::show) }
        keys.command(CatalogueKeys.HideResults) { window -> command(window.services.get<SearchService>()::hide) }
        keys.command(CatalogueKeys.ScrollResults) { window -> command(window.services.get<SearchService>()::scroll) }
        keys.command(CatalogueKeys.InstallResult) { window -> command(window.services.get<SearchService>()::install) }
        keys.command(CatalogueKeys.ChooseInstall) { window -> command(window.services.get<InstallChoices>()::choose) }
        keys.command(CatalogueKeys.InstallInto) { window -> command(window.services.get<InstallChoices>()::installInto) }
        keys.command(CatalogueKeys.InstallNewPack) { window ->
            val choices = window.services.get<InstallChoices>()
            command { request -> choices.installNewPack(request, window.packMaking()) }
        }
        keys.command(CatalogueKeys.RetryChoice) { window ->
            val choices = window.services.get<InstallChoices>()
            command { choices.retry() }
        }
        keys.command(CatalogueKeys.DismissInstall) { window ->
            val choices = window.services.get<InstallChoices>()
            command { choices.dismiss() }
        }
        keys.command(CatalogueKeys.ShowProject) { page ->
            val model = page.services.get<ProjectPageModel>()
            command { visit -> model.show(visit.target, visit.visit) }
        }
        keys.command(CatalogueKeys.HideProject) { page -> command(page.services.get<ProjectPageModel>()::hide) }
        keys.command(CatalogueKeys.ReloadProject) { page ->
            val model = page.services.get<ProjectPageModel>()
            val build = page.services.get<BuildPageModel>()
            command {
                model.reload()
                build.reload()
            }
        }
        keys.command(CatalogueKeys.LoadVersions) { page ->
            val model = page.services.get<ProjectPageModel>()
            command { model.loadVersions() }
        }
        keys.command(CatalogueKeys.RetryVersions) { page ->
            val model = page.services.get<ProjectPageModel>()
            command { model.retryVersions() }
        }
        keys.command(CatalogueKeys.InstallProject) { page ->
            val model = page.services.get<ProjectPageModel>()
            command { install -> model.install(install.versionId) }
        }
        keys.command(CatalogueKeys.RetryInstall) { page ->
            val model = page.services.get<ProjectPageModel>()
            command { model.retryInstall() }
        }
        keys.command(CatalogueKeys.ShowBuild) { page ->
            val build = page.services.get<BuildPageModel>()
            command { visit -> build.show(visit.versionId, visit.visit) }
        }
        keys.command(CatalogueKeys.ShowPack) { page ->
            val model = page.services.get<PackPageModel>()
            command { visit -> model.show(visit.origin, visit.packId, visit.visit) }
        }
        keys.command(CatalogueKeys.HidePack) { page -> command(page.services.get<PackPageModel>()::hide) }
        keys.command(CatalogueKeys.RetryPack) { page ->
            val model = page.services.get<PackPageModel>()
            command { model.retry() }
        }
    }
}

private fun LevelContext.browse(): BrowseState = services.get<BrowseState>()

/** The packs module as an install that makes a pack asks it, null where the build does not carry it. */
private fun LevelContext.packMaking(): PackMaking? {
    val create = findCommand(PackKeys.CreatePack) ?: return null
    val dismiss = findCommand(PackKeys.DismissInstall) ?: return null
    val installs = find(PackKeys.Installs) ?: return null
    return PackMaking(create::run, installs.state, dismiss::run)
}

/** The folder every pack's folder sits in. */
private fun LevelServices.instancesDir(): Path = InstanceFolders.under(AppFiles.found.folder)

/** What [loader] makes of mods on [mcVersion], as the launch answers it now. */
private fun LevelServices.modsOf(loader: String?, mcVersion: String): LoaderMods =
    find<RuntimeChoices>()?.mods(loader, mcVersion) ?: LoaderRegistry().modsFor(loader, mcVersion)

/** The loaders whose builds of a mod [loader] runs on [mcVersion]. */
private fun LevelServices.buildsFor(loader: String, mcVersion: String): List<String> = modsOf(loader, mcVersion).builds

/** Whether the source [origin] holds the mods of its packs to their build, as the source states it now. */
private fun LevelServices.keepsMods(origin: PackOrigin): Boolean = find<PackWorks>()?.work(origin)?.keepsModsToTheBuild == true

private val log = LoggerFactory.getLogger("dev.hivens.catalogue.Module")

/**
 * A project search as the window's search asks for one: the search and the builds from the
 * project source that searches the type, and the install of a build into the target pack and
 * what that pack holds from the engine.
 */
internal class ShelfProjects(private val shelf: SourceShelf, private val host: LevelServices) : ProjectCatalogue {
    override fun sourceOf(type: String): String? = shelf.searching(type)?.id

    override suspend fun search(type: String, query: String, filters: Set<SearchFilter>, offset: Int, limit: Int, sort: BrowseSort): List<ProjectHit> {
        val source = shelf.searching(type)
        if (source == null) {
            log.info("browse: no module brings a source that searches '{}'", type)
            return emptyList()
        }
        return source.listing.search(type, query, filters, offset, limit, sort)
    }

    override suspend fun installNewest(type: String, projectId: String, pack: ContentDestination.Pack): ModInstaller.Outcome? {
        val source = shelf.searching(type)
        val builds = source?.listing?.builds ?: throw SourceCannotInstall(source?.id)
        return chooseBuild(builds.of(projectId), pack.mcVersion, pack.runs)
            ?.let { host.get<ModInstaller>().install(pack.dir, builds, it, pack.mcVersion, pack.loader) }
    }

    override suspend fun presentProjects(type: String, dir: Path): Set<String> =
        shelf.searching(type)?.listing?.builds?.let { host.get<ModInstaller>().presentProjects(dir, it) }.orEmpty()
}

/** The engine as the install that asks where needs it. */
internal class EngineInstallWork(private val host: LevelServices) : InstallWork {
    override fun buildsOf(source: String): ProjectBuilds? = host.get<SourceShelf>().projects(source)?.builds

    override suspend fun candidates(projectId: String, listing: List<ProjectBuild>): List<InstallTargets.Candidate> =
        host.get<InstallTargets>().forProject(projectId, listing)

    override suspend fun install(dir: Path, source: ProjectBuilds, build: ProjectBuild, mc: String, loader: String): ModInstaller.Outcome =
        host.get<ModInstaller>().install(dir, source, build, mc, loader)

    override suspend fun packOf(id: String): PackInstance? = host.get<PackRepository>().get(id)

    override fun destinationOf(pack: PackInstance): ContentDestination.Pack =
        ContentDestination.Pack.of(pack, host.instancesDir(), host::keepsMods, host::buildsFor)
}

/** What the palette shows the results on: one project, found. */
private fun sampleResults(): SearchResults = SearchResults(
    status = SearchStatus.Loaded,
    projects = listOf(ProjectHit(projectId = "sample", title = "Sample Project", description = "A project as a search shows one.", author = "Author", downloads = 1_250_000, follows = 4_200)),
)

/** What the palette shows the rail's project blocks on. Invented, since a real project's people are not ours to show. */
private fun sampleOpenProject(): OpenProject = OpenProject(
    targetKey = "preview:project",
    title = "Sample Mod",
    slug = "sample-mod",
    source = "sample",
    gameVersions = listOf(GameVersionGroup("1.21.1", listOf("1.21.1"))),
    loaders = listOf("fabric", "neoforge"),
    categories = listOf("technology", "utility"),
    links = listOf(ProjectLink(ProjectLinkKind.Source, "https://example.invalid/source")),
)

/** A project page to show the page's widgets on where there is no project. Display data only. */
private fun sampleProjectPage(): ProjectPageView = ProjectPageView(
    target = ProjectTarget.Catalogue(ProjectRef("sample", "sample")),
    visit = "sample",
    loading = false,
)
