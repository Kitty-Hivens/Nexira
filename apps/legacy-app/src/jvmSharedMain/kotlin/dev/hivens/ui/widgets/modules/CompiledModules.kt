package dev.hivens.ui.widgets.modules

import dev.hivens.launcher.di.HOST_ID as LAUNCHER_HOST_ID
import dev.hivens.module.api.HostGates
import dev.hivens.accounts.AccountsModule
import dev.hivens.app.information.AppInformationModule
import dev.hivens.app.notices.AppNoticesModule
import dev.hivens.catalogue.CatalogueModule
import dev.hivens.editor.EditorModule
import dev.hivens.history.HistoryModule
import dev.hivens.i18n.I18nModule
import dev.hivens.look.colour.ColourModule
import dev.hivens.look.colour.nx.controls.ColourNxControls
import dev.hivens.look.cursor.CursorModule
import dev.hivens.look.cursor.nx.CursorNxModule
import dev.hivens.look.cursor.system.CursorSystemModule
import dev.hivens.look.sound.SoundModule
import dev.hivens.look.sound.pixel.SoundPixelModule
import dev.hivens.look.icon.IconModule
import dev.hivens.look.icon.google.rounded.IconGoogleRoundedModule
import dev.hivens.look.manager.LookManagerModule
import dev.hivens.look.motion.MotionModule
import dev.hivens.look.motion.nx.MotionNxModule
import dev.hivens.look.motion.nx.controls.MotionNxControls
import dev.hivens.look.packs.LookPacksModule
import dev.hivens.look.shape.ShapeModule
import dev.hivens.look.shape.nx.ShapeNxModule
import dev.hivens.look.shape.rounded.ShapeRoundedModule
import dev.hivens.look.stroke.StrokeModule
import dev.hivens.look.stroke.nx.StrokeNxModule
import dev.hivens.look.surface.SurfaceModule
import dev.hivens.look.surface.nx.SurfaceNxModule
import dev.hivens.look.timing.TimingModule
import dev.hivens.look.timing.nx.TimingNxModule
import dev.hivens.look.feedback.FeedbackModule
import dev.hivens.look.feedback.nx.FeedbackNxModule
import dev.hivens.look.type.TypeModule
import dev.hivens.look.type.nx.TypeNxModule
import dev.hivens.launch.LaunchModule
import dev.hivens.loader.cleanroom.CleanroomModule
import dev.hivens.loader.fabric.FabricModule
import dev.hivens.loader.forge.ForgeModule
import dev.hivens.loader.liteloader.LiteLoaderModule
import dev.hivens.loader.lwjgl3ify.Lwjgl3ifyModule
import dev.hivens.packs.PacksModule
import dev.hivens.source.mirror.MirrorSourceModule
import dev.hivens.source.modrinth.ModrinthSourceModule
import dev.hivens.themes.ThemesModule
import dev.hivens.module.api.CompiledModule
import dev.hivens.widget.api.InterfaceDocument
import dev.hivens.widget.api.KernelContributions
import dev.hivens.module.api.ModuleList
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.ApiVersion
import dev.hivens.module.ModuleGraph
import dev.hivens.module.ModuleNode
import dev.hivens.pages.PagesModule
import dev.hivens.ui.screens.LauncherScreensModule
import dev.hivens.update.module.UpdateModule
import dev.hivens.boot.screen.BootScreenModule
import dev.hivens.recovery.RecoveryModule
import dev.hivens.system.api.SystemApi
import dev.hivens.system.info.SystemInfoModule
import dev.hivens.console.ConsoleModule
import dev.hivens.diagnostics.DiagnosticsModule
import dev.hivens.console.page.ConsolePageModule
import dev.hivens.notices.nx.NoticesNxModule
import dev.hivens.players.PlayersModule
import dev.hivens.news.feed.NewsFeedModule
import dev.hivens.layout.containers.LayoutContainersModule
import dev.hivens.decor.DecorModule
import dev.hivens.input.bindings.InputBindingsModule
import dev.hivens.sessions.strip.SessionsStripModule
import dev.hivens.theme.picker.page.ThemePickerPageModule
import dev.hivens.about.page.AboutPageModule
import dev.hivens.settings.page.SettingsPageModule
import dev.hivens.profile.page.ProfilePageModule
import dev.hivens.auth.smartycraft.SmartyCraftModule
import dev.hivens.wardrobe.WardrobeModule
import dev.hivens.wardrobe.page.WardrobePageModule
import dev.hivens.background.page.BackgroundPageModule
import dev.hivens.pack.ui.kit.PackUiKitModule
import dev.hivens.library.page.LibraryPageModule
import dev.hivens.home.page.HomePageModule
import dev.hivens.pack.versions.page.PackVersionsPageModule
import dev.hivens.pack.page.PackPageModule
import dev.hivens.pack.page.card.PackPageCardModule
import dev.hivens.content.kit.ContentKitModule
import dev.hivens.backgrounds.BackgroundsModule
import dev.hivens.places.PlacesModule
import dev.hivens.media.player.MediaModule
import dev.hivens.sky.SkyModule
import dev.hivens.packs.place.PacksPlaceModule
import dev.hivens.ui.layers.UiLayersModule
import dev.hivens.ui.nx.NxUiModule
import dev.hivens.news.NewsModule
import dev.hivens.worlds.WorldsModule
import dev.hivens.worlds.nx.WorldsNxModule
import dev.hivens.news.curated.CuratedModule
import dev.hivens.news.minecraft.MinecraftNewsModule
import dev.hivens.news.packs.PacksNewsModule
import dev.hivens.news.syndication.SyndicationModule
import dev.hivens.background.api.BackgroundApi
import dev.hivens.notices.api.NoticesApi
import dev.hivens.activity.ActivityModule
import dev.hivens.activity.nx.ActivityNxModule
import dev.hivens.accounts.nx.AccountsNxModule
import dev.hivens.sessions.SessionsModule
import dev.hivens.catalogue.kit.CatalogueKitModule
import dev.hivens.browse.page.BrowsePageModule
import dev.hivens.catalogue.pack.page.CataloguePackPageModule
import dev.hivens.project.page.ProjectPageModule
import dev.hivens.projectbuild.page.ProjectBuildPageModule

/**
 * The modules compiled into this build. Carrying one is not using it: the host brings
 * in a module's keys only where the document names it, the same as a jar's.
 */
val CompiledModules: List<CompiledModule> =
    listOf(
        AppInformationModule, AppNoticesModule, I18nModule, ThemesModule, LookManagerModule, ColourModule, LookPacksModule, ColourNxControls,
        MotionModule, MotionNxModule, MotionNxControls,
        ShapeModule, ShapeNxModule, ShapeRoundedModule,
        StrokeModule, StrokeNxModule,
        SurfaceModule, SurfaceNxModule,
        TimingModule, TimingNxModule,
        FeedbackModule, FeedbackNxModule,
        TypeModule, TypeNxModule,
        IconModule, IconGoogleRoundedModule,
        CursorModule, CursorSystemModule, CursorNxModule,
        LaunchModule, ForgeModule, FabricModule, CleanroomModule, Lwjgl3ifyModule, LiteLoaderModule, PacksModule, AccountsModule, SmartyCraftModule, WardrobeModule, CatalogueModule, MirrorSourceModule, ModrinthSourceModule,
        PagesModule, HistoryModule, LauncherScreensModule, ThemePickerPageModule, AboutPageModule, BackgroundPageModule, WardrobePageModule, ProfilePageModule, SettingsPageModule, PackUiKitModule, HomePageModule, LibraryPageModule, PackVersionsPageModule, PackPageModule, PackPageCardModule, LayoutContainersModule, DecorModule, InputBindingsModule, EditorModule, ContentKitModule, CatalogueKitModule, BrowsePageModule, CataloguePackPageModule, ProjectPageModule, ProjectBuildPageModule,
        UpdateModule, BootScreenModule, RecoveryModule, SystemInfoModule, DiagnosticsModule, SessionsModule, SessionsStripModule, ConsoleModule, ConsolePageModule, NoticesNxModule, ActivityModule, AccountsNxModule, ActivityNxModule, WorldsModule, WorldsNxModule, PlayersModule, NewsModule, CuratedModule, MinecraftNewsModule, PacksNewsModule, SyndicationModule, NewsFeedModule, MediaModule, BackgroundsModule,
        SoundModule, SoundPixelModule, PlacesModule, SkyModule, PacksPlaceModule,
        UiLayersModule,
        NxUiModule,
    ) + PlatformModules

/**
 * The modules this build carries on one platform and not the other: a provider over a system library that exists on
 * one, say. Apart from the list above because that list is compiled for every platform, and a module that is not
 * there cannot be named there.
 */
internal expect val PlatformModules: List<CompiledModule>

/**
 * The kinds of contribution read out of every jar: the ones the widget kernel declares and
 * the ones the APIs of [modules] add (see [CompiledModule.contributionKinds]).
 */
fun offeredContributionKinds(modules: List<CompiledModule> = CompiledModules): List<Class<out ModuleContribution>> =
    (KernelContributions.kinds + modules.flatMap { it.contributionKinds }).distinct()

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
    HostDomainApi(BackgroundApi.ID, BackgroundApi.VERSION, BackgroundApi::class.java.name.substringBeforeLast('.')),
    HostDomainApi(NoticesApi.ID, NoticesApi.VERSION, NoticesApi::class.java.name.substringBeforeLast('.')),
)

/**
 * The host in the graph: the kernel's APIs it offers under, the domain APIs it answers, and the two gates it keeps
 * over its own dangerous services, all there for whatever requires them. What it offers every module alike
 * ([HostOffers]) is not here, because nothing declares it.
 *
 * A gate is at 1.0 and stays there, since it publishes no packages and carries no contract for a version to
 * describe. See [HostGates].
 */
private val HostNode = ModuleNode(
    HOST_ID,
    KernelApis + HostDomainApis.associate { it.id to it.version } +
        listOf(HostGates.SECRETS).associateWith { ApiVersion(1, 0) },
)

/** The host's id in the module graph, which no module takes. */
internal const val HOST_ID = LAUNCHER_HOST_ID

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

