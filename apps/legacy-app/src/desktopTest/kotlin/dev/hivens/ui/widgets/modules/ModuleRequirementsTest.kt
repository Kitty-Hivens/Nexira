package dev.hivens.ui.widgets.modules

import dev.hivens.pack.mods.api.PackModsApi
import dev.hivens.accounts.CredentialsManager
import dev.hivens.sound.api.SoundApi as ClipsApi
import dev.hivens.background.api.BackgroundApi
import dev.hivens.activity.api.ActivityApi
import dev.hivens.ui.layers.UiLayersApi
import dev.hivens.ui.nx.NxUi
import dev.hivens.about.page.api.AboutPageApi
import dev.hivens.background.page.api.BackgroundPageApi
import dev.hivens.boot.api.BootApi
import dev.hivens.browse.page.api.BrowsePageApi
import dev.hivens.catalogue.pack.page.api.CataloguePackPageApi
import dev.hivens.console.ConsoleModule
import dev.hivens.console.api.ConsoleApi
import dev.hivens.history.api.HistoryApi
import dev.hivens.home.page.api.HomePageApi
import dev.hivens.look.colour.api.ColourApi
import dev.hivens.look.cursor.api.CursorApi
import dev.hivens.look.feedback.api.FeedbackApi
import dev.hivens.look.icon.api.IconApi
import dev.hivens.look.motion.api.MotionApi
import dev.hivens.look.shape.api.ShapeApi
import dev.hivens.look.sound.api.SoundApi
import dev.hivens.look.stroke.api.StrokeApi
import dev.hivens.look.surface.api.SurfaceApi
import dev.hivens.look.timing.api.TimingApi
import dev.hivens.look.type.api.TypeApi
import dev.hivens.media.api.MediaApi
import dev.hivens.pack.page.api.PackPageApi
import dev.hivens.pack.versions.page.api.PackVersionsPageApi
import dev.hivens.pages.api.PagesApi
import dev.hivens.places.api.PlacesApi
import dev.hivens.profile.page.api.ProfilePageApi
import dev.hivens.project.page.api.ProjectPageApi
import dev.hivens.projectbuild.page.api.ProjectBuildPageApi
import dev.hivens.rails.api.RailsApi
import dev.hivens.recovery.api.RecoveryApi
import dev.hivens.sessions.api.SessionsApi
import dev.hivens.settings.page.api.SettingsPageApi
import dev.hivens.theme.picker.page.api.ThemePickerPageApi
import dev.hivens.update.api.UpdateApi
import dev.hivens.smartycraft.api.SmartyCraftApi
import dev.hivens.wardrobe.api.WardrobeApi
import dev.hivens.wardrobe.page.api.WardrobePageApi
import dev.hivens.accounts.api.AccountsApi
import dev.hivens.accounts.provider.api.AccountProviderApi
import dev.hivens.accounts.sessions.api.AccountSessionsApi
import dev.hivens.accounts.provider.api.AccountProviderContribution
import dev.hivens.app.files.api.AppFilesApi
import dev.hivens.app.information.api.AppInformationApi
import dev.hivens.app.notices.api.AppNoticesApi
import dev.hivens.audio.api.AudioApi
import dev.hivens.media.session.MediaSessionModule
import dev.hivens.playback.api.PlaybackApi
import dev.hivens.player.api.PlayerApi
import dev.hivens.catalogue.api.CatalogueApi
import dev.hivens.editor.EditorSession
import dev.hivens.i18n.I18nModule
import dev.hivens.i18n.api.I18nApi
import dev.hivens.launch.api.LaunchApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.packs.api.PacksApi
import dev.hivens.themes.api.ThemesApi
import dev.hivens.module.api.CompiledModule
import dev.hivens.widget.api.InterfaceDocument
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleList
import dev.hivens.diagnostics.api.DiagnosticsApi
import dev.hivens.news.api.NewsApi
import dev.hivens.backgrounds.BackgroundsModule
import dev.hivens.decor.api.DecorApi
import dev.hivens.filepicker.api.FilePickerApi
import dev.hivens.news.curated.CuratedModule
import dev.hivens.notices.NoticesModule
import dev.hivens.notices.api.NoticesApi
import dev.hivens.widget.api.WidgetStates
import dev.hivens.video.api.VideoApi
import dev.hivens.video.fetch.VideoFetchModule
import dev.hivens.video.fetch.api.VideoFetchApi
import dev.hivens.video.fetch.ytdlp.VideoFetchYtDlpModule
import dev.hivens.worlds.api.WorldsApi
import dev.hivens.module.ApiVersion
import dev.hivens.module.ModuleGraph
import dev.hivens.module.ModuleNode
import dev.hivens.module.api.HostGates
import java.lang.classfile.ClassFile
import java.lang.classfile.constantpool.Utf8Entry
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import kotlin.io.path.extension
import kotlin.io.path.isDirectory
import kotlin.io.path.readBytes
import kotlin.test.Test
import dev.hivens.system.api.SystemApi
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import dev.hivens.ui.host.HandedOver

/** [modules] by what they require of each other. */
private fun moduleGraph(modules: List<CompiledModule> = CompiledModules): ModuleGraph =
    ModuleGraph.of(listOf(HostNode) + modules.map { ModuleNode(it.id, offersOf(it), it.requires, it.uses) })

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

/**
 * What the modules compiled into the build say of each other is what their classes do: every API of
 * another module a module's code names is one it requires or uses, and it declares no other. All of them
 * run, and what one requires comes in with it.
 */
class ModuleRequirementsTest {

    /**
     * Where each module API's classes live, by API id. Declared here and nowhere else: it is what this
     * check reads a package back to an API with, and the launcher itself has no use for it, since a jar
     * is shown every class it has.
     *
     * [`every module API offered has a package here`] holds it to the APIs this build actually offers,
     * so a new one cannot quietly widen what a module may name without declaring.
     */
    private val packagesOf: Map<String, Set<String>> =
        (listOf(NxUi.ID to NxUi, BackgroundApi.ID to BackgroundApi, ClipsApi.ID to ClipsApi, I18nApi.ID to I18nApi, AboutPageApi.ID to AboutPageApi, AccountsApi.ID to AccountsApi, AccountProviderApi.ID to AccountProviderApi, AccountSessionsApi.ID to AccountSessionsApi, ActivityApi.ID to ActivityApi, AppFilesApi.ID to AppFilesApi, PackModsApi.ID to PackModsApi, AppInformationApi.ID to AppInformationApi, AppNoticesApi.ID to AppNoticesApi, AudioApi.ID to AudioApi, PlaybackApi.ID to PlaybackApi, PlayerApi.ID to PlayerApi, VideoApi.ID to VideoApi, VideoFetchApi.ID to VideoFetchApi, BackgroundPageApi.ID to BackgroundPageApi, BootApi.ID to BootApi, BrowsePageApi.ID to BrowsePageApi, CatalogueApi.ID to CatalogueApi, CataloguePackPageApi.ID to CataloguePackPageApi, ColourApi.ID to ColourApi, ConsoleApi.ID to ConsoleApi, CursorApi.ID to CursorApi, DecorApi.ID to DecorApi, DiagnosticsApi.ID to DiagnosticsApi, FeedbackApi.ID to FeedbackApi, FilePickerApi.ID to FilePickerApi, HistoryApi.ID to HistoryApi, HomePageApi.ID to HomePageApi, IconApi.ID to IconApi, LaunchApi.ID to LaunchApi, LookApi.ID to LookApi, MediaApi.ID to MediaApi, MotionApi.ID to MotionApi, NewsApi.ID to NewsApi, NoticesApi.ID to NoticesApi, PackPageApi.ID to PackPageApi, PackVersionsPageApi.ID to PackVersionsPageApi, PacksApi.ID to PacksApi, PagesApi.ID to PagesApi, PlacesApi.ID to PlacesApi, ProfilePageApi.ID to ProfilePageApi, ProjectBuildPageApi.ID to ProjectBuildPageApi, ProjectPageApi.ID to ProjectPageApi, RailsApi.ID to RailsApi, RecoveryApi.ID to RecoveryApi, SessionsApi.ID to SessionsApi, SettingsPageApi.ID to SettingsPageApi, ShapeApi.ID to ShapeApi, SmartyCraftApi.ID to SmartyCraftApi, SoundApi.ID to SoundApi, StrokeApi.ID to StrokeApi, SurfaceApi.ID to SurfaceApi, ThemePickerPageApi.ID to ThemePickerPageApi, ThemesApi.ID to ThemesApi, TimingApi.ID to TimingApi, TypeApi.ID to TypeApi, UiLayersApi.ID to UiLayersApi, UpdateApi.ID to UpdateApi, WardrobeApi.ID to WardrobeApi, WardrobePageApi.ID to WardrobePageApi, WorldsApi.ID to WorldsApi)
            .associate { (id, api) -> id to setOf(api.javaClass.name.substringBeforeLast('.')) }) +
            HostDomainApis.associate { it.id to setOf(it.packageName) }

    @Test
    fun `every module API offered has a package here`() {
        // Without this the map above could fall behind quietly: an API missing from it is read as not
        // being a module API at all, so a module naming its classes passes the check below for free.
        val offered = offeredApis().keys.filter { id -> CompiledModules.any { id in it.provides } || id in HostDomainApis.map { it.id } }
        assertEquals(emptyList(), offered.filterNot { it in packagesOf }, "APIs with no package in packagesOf")
    }

    @Test
    fun `what the host hands over from before the modules is what the modules claim`() {
        // The host names these as leaf names, since they are what a launcher from before the modules wrote on
        // disk and it may not name a module's own class. So the two sides can drift, and a drift is silent: the
        // module claims a folder nobody hands it, and a person's own translations stop arriving. Here is where
        // that stops being silent. A test may name a module, which is why the check lives on this side.
        assertTrue(I18nModule.TRANSLATIONS_DIR in HandedOver, "the host hands over no folder by the name the language module claims")
        assertTrue(EditorSession.PRESETS in HandedOver, "the host hands over no folder by the name the editor claims")
        assertTrue(CuratedModule.POOL_FILE in HandedOver, "the host hands over no file by the name the curated channel claims")
        assertTrue(BackgroundsModule.SETTINGS_FILE in HandedOver, "the host hands over no file by the name the backgrounds claim")
        assertTrue(BackgroundsModule.COPIES in HandedOver, "the host hands over no folder by the name the backgrounds claim")
        assertTrue(ConsoleModule.SETTINGS_FILE in HandedOver, "the host hands over no file by the name the console claims")
        assertTrue(MediaSessionModule.COVERS in HandedOver, "the host hands over no folder by the name the media session claims")
        assertTrue(VideoFetchModule.CACHE in HandedOver, "the host hands over no folder by the name the fetched videos claim")
        assertTrue(VideoFetchYtDlpModule.TOOLS in HandedOver, "the host hands over no folder by the name yt-dlp claims")
        assertTrue(NoticesModule.HISTORY_FILE in HandedOver, "the host hands over no file by the name the notices claim")
        assertTrue(CredentialsManager.FILE in HandedOver, "the host hands over no file by the name the accounts claim")
    }

    @Test
    fun `every module compiled in runs, with no circle and nothing missing`() {
        val graph = moduleGraph()
        assertEquals(emptyMap(), graph.waiting)
        assertEquals(CompiledModules.map { it.id }.toSet() + HOST_ID, graph.order.toSet(), "every module, and the host, which offers its APIs")
    }

    /** Who signs a person in is a build's to choose, the ones it ships among them. */
    @Test
    fun `a build without the account providers it ships is whole`() {
        val without = CompiledModules.filter { module -> module.contributions.none { it is AccountProviderContribution } }
        assertEquals(2, CompiledModules.size - without.size, "the providers the launcher ships")
        assertEquals(emptyMap(), moduleGraph(without).waiting)
    }

    /** The first is the form a launcher with no accounts opens on, and Microsoft has yet to approve the application the other signs in as. */
    @Test
    fun `SmartyCraft is offered before Microsoft`() {
        val offered = CompiledModules.flatMap { it.contributions }.filterIsInstance<AccountProviderContribution>().sortedBy { it.rank }
        assertEquals(listOf("smartycraft", "microsoft"), offered.map { it.provider })
    }

    @Test
    fun `a module declares the APIs its classes name, and no other`() {
        val wrong = CompiledModules.mapNotNull { module ->
            val named = apisNamedBy(module) - module.provides.keys
            val declared = (module.requires.keys + module.uses.keys).filter { packagesOf[it] != null }.toSet()
            if (named == declared) null else "${module.id} names ${(named - declared)} undeclared and declares ${(declared - named)} for nothing"
        }
        assertEquals(emptyList(), wrong)
    }

    /**
     * A module reaches another through its API, or by the version the other states for what it lets others draw with. One
     * that states none has nothing in its own package for anybody else, unless that package is the published API itself.
     */
    @Test
    fun `no module names the classes of another that offers none`() {
        val published = packagesOf.values.flatten().toSet()
        val closed = CompiledModules.filter { it.version == null && it.javaClass.packageName !in published }
            .associate { it.id to it.javaClass.packageName.replace('.', '/') + "/" }
        val wrong = CompiledModules.flatMap { module ->
            val own = module.javaClass.packageName.replace('.', '/') + "/"
            val names = classesNamedBy(module)
            closed.filter { (id, pkg) -> id != module.id && !own.startsWith(pkg) && !pkg.startsWith(own) && names.any { it.startsWith(pkg) && '/' !in it.removePrefix(pkg) } }
                .keys.map { "${module.id} -> $it" }
        }
        assertEquals(emptySet(), wrong.toSet() - ReachedAround, "through the API, or the one reached states a version")
        assertEquals(emptySet(), ReachedAround - wrong.toSet(), "no longer so, take it off the list")
    }

    @Test
    fun `a module does not both require and use one thing, and names only what is offered`() {
        CompiledModules.forEach { module ->
            assertEquals(emptySet(), module.requires.keys intersect module.uses.keys, module.id)
            assertEquals(emptySet(), (module.requires.keys + module.uses.keys) - offeredApis().keys - HostApiOffers.keys, module.id)
        }
    }

    @Test
    fun `a module of an API it publishes and a version it states is offered by both`() {
        val module = object : CompiledModule {
            override val id = "test.base"
            override val name = id
            override val version = ApiVersion(1, 3)
            override val provides = mapOf("test.base.api" to ApiVersion(2, 0))
            override val contributions: List<ModuleContribution> = emptyList()
        }
        assertEquals(mapOf("test.base" to ApiVersion(1, 3), "test.base.api" to ApiVersion(2, 0)), offeredApis(listOf(module)) - KernelApis.keys - HostDomainApis.map { it.id }.toSet())
    }

    @Test
    fun `a jar may require the kernel's module list, whose classes it sees already, and the host offers it`() {
        assertEquals(ModuleList.VERSION, offeredApis(emptyList())[ModuleList.API])
        assertEquals(HOST_ID, moduleGraph(emptyList()).providerOf(ModuleList.API))
        assertEquals(ModuleList.VERSION, moduleGraph(emptyList()).versionOf(ModuleList.API))
        assertEquals(listOf(ModuleList::class), HostApiOffers[ModuleList.API])
    }

    @Test
    fun `a jar may require the kernel's document, whose classes it sees already, and the host offers it`() {
        assertEquals(InterfaceDocument.VERSION, offeredApis(emptyList())[InterfaceDocument.API])
        assertEquals(HOST_ID, moduleGraph(emptyList()).providerOf(InterfaceDocument.API), "the host answers it in the graph")
        assertEquals(InterfaceDocument.VERSION, moduleGraph(emptyList()).versionOf(InterfaceDocument.API))
        assertEquals(listOf(InterfaceDocument::class, WidgetStates::class), HostApiOffers[InterfaceDocument.API], "and hands the document and its widgets' state to the modules depending on it")
    }

    /** The APIs whose packages the classes [module] is built of name, its own contract's classes left out. */
    private fun apisNamedBy(module: CompiledModule): Set<String> {
        val names = classesNamedBy(module)
        return packagesOf.filterValues { packages -> packages.any { pkg -> names.any { it.startsWith(pkg.replace('.', '/') + "/") } } }.keys
    }

    private fun classesNamedBy(module: CompiledModule): Set<String> = named.getOrPut(module.id) {
        val root = Paths.get(module.javaClass.protectionDomain.codeSource.location.toURI())
        val names = if (root.isDirectory()) namesIn(root) else FileSystems.newFileSystem(root).use { namesIn(it.getPath("/")) }
        assertTrue(names.isNotEmpty(), "${module.id} has no classes at $root")
        names
    }

    private val named = HashMap<String, Set<String>>()

    /** Every class any class file under [root] names, in its descriptors as well. */
    private fun namesIn(root: Path): Set<String> = Files.walk(root).use { paths -> paths.filter { it.extension == "class" }.toList() }
        .flatMap { file ->
            ClassFile.of().parse(file.readBytes()).constantPool().filterIsInstance<Utf8Entry>()
                .flatMap { entry -> NAME.findAll(entry.stringValue()).map { it.value }.toList() }
        }
        .toSet()

    private companion object {
        val NAME = Regex("""dev/hivens(/[A-Za-z0-9_$]+)+""")

        /** What is still reached around an API, each to be taken off as it is put right. Nothing is added here. */
        val ReachedAround: Set<String> = setOf(
            "nexira.packs -> nexira.launch",
            "nexira.pack.ui.kit -> nexira.launch",
            "nexira.home.page -> nexira.launch",
            "nexira.pack.page -> nexira.launch",
            "nexira.console -> nexira.launch",
            "nexira.settings.page -> nexira.console.page",
            "nexira.pack.page -> nexira.console.page",
            "nexira.profile.page -> nexira.wardrobe.page",
        )
    }

    @Test
    fun `a domain API the host answers is offered by the host, with the package a jar naming it is shown`() {
        val system = HostDomainApis.single { it.id == SystemApi.ID }
        assertEquals(SystemApi.VERSION, offeredApis(emptyList())[SystemApi.ID])
        assertEquals(HOST_ID, moduleGraph().providerOf(SystemApi.ID), "a module requiring it needs nothing but the host")
    }
}
