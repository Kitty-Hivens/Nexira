package hivens.ui.widgets.modules

import hivens.core.api.HostApis
import hivens.accounts.AccountsModule
import hivens.catalogue.CatalogueModule
import hivens.editor.EditorModule
import hivens.history.HistoryModule
import hivens.i18n.I18nModule
import hivens.look.colour.api.ColourModule
import hivens.look.colour.nx.controls.ColourNxControls
import hivens.look.cursor.api.CursorModule
import hivens.look.cursor.nx.CursorNxModule
import hivens.look.cursor.system.CursorSystemModule
import hivens.look.sound.api.SoundModule
import hivens.look.sound.pixel.SoundPixelModule
import hivens.look.icon.api.IconModule
import hivens.look.icon.google.rounded.IconGoogleRoundedModule
import hivens.look.manager.LookManagerModule
import hivens.look.motion.api.MotionModule
import hivens.look.motion.nx.MotionNxModule
import hivens.look.motion.nx.controls.MotionNxControls
import hivens.look.packs.LookPacksModule
import hivens.look.shape.api.ShapeModule
import hivens.look.shape.nx.ShapeNxModule
import hivens.look.stroke.api.StrokeModule
import hivens.look.stroke.nx.StrokeNxModule
import hivens.look.surface.api.SurfaceModule
import hivens.look.surface.nx.SurfaceNxModule
import hivens.look.timing.api.TimingModule
import hivens.look.timing.nx.TimingNxModule
import hivens.look.feedback.api.FeedbackModule
import hivens.look.feedback.nx.FeedbackNxModule
import hivens.look.type.api.TypeModule
import hivens.look.type.nx.TypeNxModule
import hivens.packs.PacksModule
import hivens.source.mirror.MirrorSourceModule
import hivens.source.modrinth.ModrinthSourceModule
import hivens.themes.ThemesModule
import hivens.widget.api.CompiledModule
import hivens.widget.api.InterfaceDocument
import hivens.widget.api.ModuleList
import hivens.widget.api.ModuleContribution
import hivens.widget.model.ApiVersion
import hivens.widget.model.ModuleGraph
import hivens.widget.model.ModuleNode
import hivens.pages.PagesModule
import hivens.ui.screens.LauncherScreensModule
import hivens.update.module.UpdateModule
import hivens.boot.screen.BootScreenModule
import hivens.system.api.SystemApi
import hivens.system.info.SystemInfoModule
import hivens.console.ConsoleModule
import hivens.console.page.ConsolePageModule
import hivens.notices.nx.NoticesNxModule
import hivens.players.PlayersModule
import hivens.news.feed.NewsFeedModule
import hivens.layout.containers.LayoutContainersModule
import hivens.decor.DecorModule
import hivens.input.bindings.InputBindingsModule
import hivens.sessions.strip.SessionsStripModule
import hivens.theme.picker.page.ThemePickerPageModule
import hivens.about.page.AboutPageModule
import hivens.settings.page.SettingsPageModule
import hivens.profile.page.ProfilePageModule
import hivens.wardrobe.page.WardrobePageModule
import hivens.background.page.BackgroundPageModule
import hivens.pack.ui.kit.PackUiKitModule
import hivens.library.page.LibraryPageModule
import hivens.home.page.HomePageModule
import hivens.pack.versions.page.PackVersionsPageModule
import hivens.pack.page.PackPageModule
import hivens.content.kit.ContentKitModule
import hivens.backgrounds.BackgroundsModule
import hivens.village.VillageModule
import hivens.places.PlacesModule
import hivens.media.player.MediaModule
import hivens.sky.SkyModule
import hivens.packs.place.PacksPlaceModule
import hivens.net.api.NetApi
import hivens.news.api.NewsApi
import hivens.background.api.BackgroundApi
import hivens.notices.api.NoticesApi
import hivens.activity.api.ActivityApi
import hivens.sessions.SessionsModule
import hivens.catalogue.kit.CatalogueKitModule
import hivens.browse.page.BrowsePageModule
import hivens.catalogue.pack.page.CataloguePackPageModule
import hivens.project.page.ProjectPageModule
import hivens.projectbuild.page.ProjectBuildPageModule

/**
 * The modules compiled into this build. Carrying one is not using it: the host brings
 * in a module's keys only where the document names it, the same as a jar's.
 */
val CompiledModules: List<CompiledModule> =
    listOf(
        I18nModule, ThemesModule, LookManagerModule, ColourModule, LookPacksModule, ColourNxControls,
        MotionModule, MotionNxModule, MotionNxControls,
        ShapeModule, ShapeNxModule,
        StrokeModule, StrokeNxModule,
        SurfaceModule, SurfaceNxModule,
        TimingModule, TimingNxModule,
        FeedbackModule, FeedbackNxModule,
        TypeModule, TypeNxModule,
        IconModule, IconGoogleRoundedModule,
        CursorModule, CursorSystemModule, CursorNxModule,
        PacksModule, AccountsModule, CatalogueModule, MirrorSourceModule, ModrinthSourceModule,
        PagesModule, HistoryModule, LauncherScreensModule, ThemePickerPageModule, AboutPageModule, BackgroundPageModule, WardrobePageModule, ProfilePageModule, SettingsPageModule, PackUiKitModule, HomePageModule, LibraryPageModule, PackVersionsPageModule, PackPageModule, LayoutContainersModule, DecorModule, InputBindingsModule, EditorModule, ContentKitModule, CatalogueKitModule, BrowsePageModule, CataloguePackPageModule, ProjectPageModule, ProjectBuildPageModule,
        UpdateModule, BootScreenModule, SystemInfoModule, SessionsModule, SessionsStripModule, ConsoleModule, ConsolePageModule, NoticesNxModule, PlayersModule, NewsFeedModule, MediaModule, BackgroundsModule, VillageModule,
        SoundModule, SoundPixelModule, PlacesModule, SkyModule, PacksPlaceModule,
    )

/**
 * The kinds of contribution read out of every jar: the ones the widget kernel declares and
 * the ones the APIs of [modules] add (see [CompiledModule.contributionKinds]).
 */
fun offeredContributionKinds(modules: List<CompiledModule> = CompiledModules): List<Class<out ModuleContribution>> =
    (ModuleContribution.kinds + modules.flatMap { it.contributionKinds }).distinct()

/**
 * What a jar can require beside [modules]: the APIs they publish, which a jar may have been compiled against, their ids
 * where they state a version, and the kernel's own APIs the host offers, whose classes every jar sees already.
 */
fun offeredApis(modules: List<CompiledModule> = CompiledModules): Map<String, ApiVersion> =
    modules.fold(KernelApis + HostDomainApis.associate { it.id to it.version }) { all, module -> all + offersOf(module) }

/** The kernel's APIs the host offers under, by id: what a module depends on to be handed the document or the module list. */
internal val KernelApis: Map<String, ApiVersion> = mapOf(InterfaceDocument.API to InterfaceDocument.VERSION, ModuleList.API to ModuleList.VERSION)

/** [modules] by what they require of each other. */
fun moduleGraph(modules: List<CompiledModule> = CompiledModules): ModuleGraph =
    ModuleGraph.of(listOf(HostNode) + modules.map { ModuleNode(it.id, offersOf(it), it.requires, it.uses) })

/**
 * An API of a domain whose keys the host answers itself, the system's say: by [id] at [version], its classes in
 * [packageName], which a jar that names it is shown. The host offers it in the module graph, so a module that requires
 * it is brought in beside the host.
 */
internal class HostDomainApi(val id: String, val version: ApiVersion, val packageName: String)

/** The domain APIs the host answers. */
internal val HostDomainApis: List<HostDomainApi> = listOf(
    HostDomainApi(SystemApi.ID, SystemApi.VERSION, SystemApi::class.java.name.substringBeforeLast('.')),
    HostDomainApi(NetApi.ID, NetApi.VERSION, NetApi::class.java.name.substringBeforeLast('.')),
    HostDomainApi(NewsApi.ID, NewsApi.VERSION, NewsApi::class.java.name.substringBeforeLast('.')),
    HostDomainApi(BackgroundApi.ID, BackgroundApi.VERSION, BackgroundApi::class.java.name.substringBeforeLast('.')),
    HostDomainApi(NoticesApi.ID, NoticesApi.VERSION, NoticesApi::class.java.name.substringBeforeLast('.')),
    HostDomainApi(ActivityApi.ID, ActivityApi.VERSION, ActivityApi::class.java.name.substringBeforeLast('.')),
)

/** The host in the graph: what it offers under its own APIs and the domain APIs it answers are there for whatever requires them. */
private val HostNode = ModuleNode(HOST_ID, HostApiVersions + HostDomainApis.associate { it.id to it.version })

/** The host's id in the module graph, which no module takes. */
internal const val HOST_ID = HostApis.HOST

private fun offersOf(module: CompiledModule): Map<String, ApiVersion> =
    module.version?.let { mapOf(module.id to it) }.orEmpty() + module.provides

/**
 * What the module [moduleId] declared it depends on, by the names it asks for it by: a module of [compiled] by its
 * requirements and what it uses, a jar of [jars] by what its manifest requires. Nothing for an id that is neither.
 */
internal fun dependsOn(compiled: List<CompiledModule>, jars: WidgetModules.Snapshot, moduleId: String): Set<String> =
    compiled.firstOrNull { it.id == moduleId }?.let { it.requires.keys + it.uses.keys }
        ?: jars.dependsOn[moduleId]
        ?: emptySet()

/** The module that answers [name], by an API it provides or its id: one of [compiled] first, then a jar of [jars]. */
internal fun providerOf(compiled: List<CompiledModule>, jars: WidgetModules.Snapshot, name: String): String? =
    compiled.firstOrNull { name in it.provides || it.id == name }?.id ?: jars.graph.providerOf(name)

/**
 * The modules the host brings in where the document names [named] and the jars switched on do not run without
 * [jarsRequire]: those named, and of [compiled] what any of them requires, and what that requires. Nothing else: the
 * widgets compiled in force no module on a document, so one that names none of the launcher's draws none of it.
 */
internal fun broughtIn(
    named: Set<String>,
    compiled: List<CompiledModule>,
    jarsRequire: Set<String> = emptySet(),
): Set<String> {
    val graph = moduleGraph(compiled)
    val asked = named + jarsRequire.mapNotNull(graph::providerOf)
    // The host is no module to bring in: what it offers under its APIs is there already.
    return asked + graph.requiredBy(asked) - HOST_ID
}

/**
 * The packages each module API [modules] publish lives in, by API id: what a jar that
 * names the API in its manifest is shown of the application, beside the widget kernel.
 * Each module declares them beside the API itself (see [CompiledModule.apiPackages]).
 * A module that offers itself by its id shares no classes for it, and nor does a kernel
 * API, whose classes are the kernel's.
 */
fun offeredApiPackages(modules: List<CompiledModule> = CompiledModules): Map<String, Set<String>> =
    modules.fold(KernelApis.mapValues { emptySet<String>() } + HostDomainApis.associate { it.id to setOf(it.packageName) }) { all, module -> all + (if (module.version == null) emptyMap() else mapOf(module.id to emptySet())) + module.apiPackages }
