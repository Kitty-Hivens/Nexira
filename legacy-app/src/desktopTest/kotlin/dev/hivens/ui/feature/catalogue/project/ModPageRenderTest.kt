package dev.hivens.ui.feature.catalogue.project

import dev.hivens.ui.testGraph
import dev.hivens.ui.standardSlot
import dev.hivens.ui.standardRail
import dev.hivens.ui.DocumentSlot
import kotlinx.coroutines.Dispatchers
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.hivens.catalogue.api.CatalogueKeys
import dev.hivens.catalogue.api.Disclosure
import dev.hivens.catalogue.api.GameVersionTag
import dev.hivens.catalogue.api.InstallOffer
import dev.hivens.catalogue.api.InstalledFile
import dev.hivens.catalogue.api.OpenProject
import dev.hivens.catalogue.api.ProjectCreator
import dev.hivens.catalogue.api.ProjectPageView
import dev.hivens.catalogue.api.ProjectSource
import dev.hivens.catalogue.api.ProjectTarget
import dev.hivens.catalogue.api.groupGameVersions
import dev.hivens.core.api.dto.modrinth.ModrinthDisclosures
import dev.hivens.core.api.dto.modrinth.ModrinthGameVersion
import dev.hivens.core.api.dto.modrinth.ModrinthProject
import dev.hivens.core.api.dto.modrinth.ModrinthVersion
import dev.hivens.launcher.content.ContentKind
import dev.hivens.launcher.instance.loadersFor
import dev.hivens.themes.Themes
import dev.hivens.content.kit.ImageGallery
import dev.hivens.content.kit.galleryMedia
import dev.hivens.ui.feature.catalogue.links
import dev.hivens.ui.feature.catalogue.toBuild
import dev.hivens.ui.feature.catalogue.toDetails
import dev.hivens.ui.feature.catalogue.toGallery
import dev.hivens.ui.feature.catalogue.toTags
import dev.hivens.ui.feature.catalogue.toView
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.theme.NxThemed
import dev.hivens.ui.widgets.WidgetSurfaces
import dev.hivens.widget.api.LocalScope
import dev.hivens.widget.api.LocalWidgetCommandRegistry
import dev.hivens.widget.api.LocalWidgetDataRegistry
import dev.hivens.widget.api.LocalWidgetRegistry
import dev.hivens.widget.api.LocalWidgetSurfaceRenderer
import dev.hivens.widget.api.WidgetCommandRegistry
import dev.hivens.widget.api.WidgetDataRegistry
import dev.hivens.widget.api.WidgetScope
import dev.hivens.widget.api.flowSource
import dev.hivens.widget.model.ScopeLevel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.Json
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Data
import javax.swing.SwingUtilities
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertTrue
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.catalogue.kit.ChangelogPane
import dev.hivens.catalogue.kit.VersionsPane
import dev.hivens.ui.widgets.themepicker.launcherAndControls
import dev.hivens.project.page.ProvideProjectPage
import dev.hivens.project.page.ProjectPageModule
import dev.hivens.ui.widgets.declareOwned

/**
 * The whole screen: the shell's left rail, the page, and the project-view right
 * rail beside it.
 *
 * The page cannot be judged on its own. Its metadata blocks live in a shell
 * surface that is present on every screen, so what has to look right is the three
 * columns together -- and the one thing a sheet of the page alone would never show
 * is whether the page and the rail read as one thing or as two.
 *
 * Drawn from the same fixtures the rail sheet uses, through the same kernel.
 */
class ModPageRenderTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun resource(name: String): String =
        checkNotNull(javaClass.classLoader.getResourceAsStream("catalogue/$name")) { "missing fixture $name" }
            .bufferedReader().use { it.readText() }

    private fun project(slug: String) = json.decodeFromString<ModrinthProject>(resource("$slug.project.json"))

    private fun disclosures(slug: String): List<Disclosure> =
        json.decodeFromString<ModrinthDisclosures>(resource("$slug.disclosures.json")).disclosures.map { it.toView() }

    private val gameVersions: List<GameVersionTag> by lazy {
        json.decodeFromString<List<ModrinthGameVersion>>(resource("game_versions.json")).toTags()
    }

    private val creators = listOf(
        ProjectCreator(name = "jellysquid3", role = "Owner", owner = true),
        ProjectCreator(name = "IMS", role = "Developer"),
    )

    /**
     * A page already loaded, which is what the renderers see a moment after arrival.
     * It offers no install of its own, the way a page with no installer behind it
     * reads, though its answer says the pack it would go into.
     */
    private fun state(slug: String): ProjectPageView {
        val p = project(slug)
        return ProjectPageView(
            target = ProjectTarget.Catalogue(p.id),
            visit = "sheet",
            loading = false,
            project = p.toDetails(),
            // A page reached from a pack's own browser, which is the case the primary
            // action exists for. Set here rather than resolved, because resolving it
            // reads a folder that a sheet has no business having.
            install = InstallOffer.Install("Industrial"),
        )
    }

    /**
     * The page as a jar the catalogue has never heard of.
     *
     * Every fact the catalogue would have supplied is absent, which is the only
     * state where the rail has to say so rather than show a value. Drawn through
     * the real widgets, because what is on trial is exactly the words they choose
     * for a fact nobody can answer.
     */
    private fun openLocal(): OpenProject = OpenProject(
        targetKey = "installed:cloth-config-0.6.13.jar",
        title = "Cloth Config API",
        slug = "cloth-config-0.6.13.jar",
        source = ProjectSource.Local,
        gameVersions = emptyList(),
        loaders = listOf("fabric"),
        licenseId = "LGPL-3.0-only",
        authors = listOf("shedaniel"),
        sizeBytes = 1_142_000,
    )

    private fun localState(): ProjectPageView =
        state("cloth-config").copy(
            project = null,
            file = InstalledFile(
                displayName = "Cloth Config API",
                version = "0.6.13",
                description = "Configuration Library for Minecraft Mods",
            ),
            install = InstallOffer.None,
        )

    private fun open(slug: String): OpenProject {
        val p = project(slug)
        return OpenProject(
            targetKey = "catalogue:${p.id}",
            title = p.title,
            slug = p.slug,
            source = ProjectSource.Catalogue,
            gameVersions = groupGameVersions(p.gameVersions, gameVersions),
            loaders = p.loaders,
            categories = p.categories + p.additionalCategories,
            clientSide = p.clientSide,
            serverSide = p.serverSide,
            licenseId = p.license?.id,
            licenseName = p.license?.name,
            published = p.published,
            updated = p.updated,
            links = p.links(),
            disclosures = disclosures(slug),
            creators = creators,
        )
    }

    @Composable
    private fun Screen(slug: String, local: Boolean = false) {
        val pageState = if (local) localState() else state(slug)
        val railProject = if (local) openLocal() else open(slug)
        val registry = WidgetDataRegistry().apply {
            // The rail reads the open project off its window, which the page publishes into.
            registerFactory(CatalogueKeys.OpenProject) { flowSource(MutableStateFlow<OpenProject?>(railProject)) }
            // Declared the way the page's module declares it, so the page's widgets know
            // the key they need lives on the page and find it there.
            declareOwned(ProjectPageModule)
        }
        val window = remember { windowLevel(registry) }

        CompositionLocalProvider(
            LocalWidgetRegistry provides launcherAndControls,
            LocalWidgetDataRegistry provides registry,
            LocalWidgetCommandRegistry provides remember { WidgetCommandRegistry() },
            LocalWidgetSurfaceRenderer provides WidgetSurfaces,
            LocalScope provides window,
        ) {
            Row(Modifier.fillMaxSize().background(NxColor.page)) {
                // Stand-in for appshell.leftrail, here only so the page is measured
                // against the width it really gets.
                Box(Modifier.width(56.dp).fillMaxHeight().background(NxColor.page.copy(alpha = 0.35f)))

                // The page as the screen draws it: its surface's two slots on their
                // panels, the widgets reading the page from the page's own level.
                val level = remember { window.child(ScopeLevel.Page) }
                CompositionLocalProvider(LocalScope provides level) {
                  ProvideProjectPage(pageState) {
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        NxSurface(
                            kind = SurfaceKind.Panel,
                            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 14.dp),
                        ) {
                            DocumentSlot(
                                standardSlot("screen.project", "header"),
                                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp),
                            )
                        }
                        NxSurface(
                            kind = SurfaceKind.Panel,
                            modifier = Modifier.weight(1f).fillMaxWidth()
                                .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 14.dp),
                        ) {
                            DocumentSlot(standardSlot("screen.project", "body"), Modifier.fillMaxSize())
                        }
                    }
                  }
                }

                NxSurface(
                    kind = SurfaceKind.Field,
                    // Rounded only on the edge that faces the page: the rail sits
                    // flush against the window and a corner there cuts off nothing.
                    shape = RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp),
                    modifier = Modifier.width(300.dp).fillMaxHeight(),
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        DocumentSlot(standardRail("project"), Modifier.fillMaxWidth(), spacing = 12.dp)
                    }
                }
            }
        }
    }

    /** A window level under an app level of its own: the rail reads its window, the page's widgets climb through it. */
    private fun windowLevel(registry: WidgetDataRegistry): WidgetScope =
        testGraph { graph ->
            single { WidgetScope.app(registry, graph.app, Dispatchers.Unconfined) }
        }.get<WidgetScope>().child(ScopeLevel.Window)

    private fun sheet(slug: String, name: String, local: Boolean = false) {
        val out = Path.of("build/render", name)
        Files.createDirectories(out.parent)
        val png = renderOnEdt(1500, 1000) {
            NxThemed(Themes.default, dark = true) { Screen(slug, local) }
        }
        Files.write(out, png.bytes)
        assertTrue(png.bytes.size > 40_000, "$name drew almost nothing (${png.bytes.size} bytes)")
    }

    /**
     * Builds and draws the scene on the AWT event thread, where Compose's global
     * snapshot pump runs. Driven from the test's own thread the two raced over one
     * composition, which surfaced now and then as a layout node missing from the
     * hit-test list.
     */
    private fun renderOnEdt(width: Int, height: Int, content: @Composable () -> Unit): Data {
        var png: Data? = null
        SwingUtilities.invokeAndWait {
            val scene = ImageComposeScene(width, height, density = Density(1f), content = content)
            png = try {
                var t = 0L
                repeat(24) { scene.render(t).close(); t += 16_000_000L }
                scene.render(t).encodeToData(EncodedImageFormat.PNG) ?: error("PNG encode failed")
            } finally {
                scene.close()
            }
        }
        return checkNotNull(png)
    }

    /**
     * The versions tab, on a project with a real build list.
     *
     * A table, which is what the reference shows and what a reader scanning a
     * project needs: a row per build with its facts in columns. The modal's
     * list-beside-notes answers a different question and was the wrong shape here.
     */
    @Test
    fun `the versions tab`() = versionsSheet(1160, "modpage-versions.png")

    /**
     * The same table in the width the narrowest window actually leaves it.
     *
     * The columns are fixed and together they need about 912dp, while the window
     * floors at 960 before either rail is taken off it -- so at the bottom of the
     * range the right-hand end of the table has nowhere to be. What this sheet has
     * to show is that it is reachable rather than gone, and that the headings
     * still sit over their own columns.
     */
    @Test
    fun `the versions tab in a narrow panel`() = versionsSheet(620, "modpage-versions-narrow.png")

    private fun versionsSheet(width: Int, name: String) {
        val out = Path.of("build/render", name)
        Files.createDirectories(out.parent)
        // A captured build list. Its file records were trimmed to a size when the
        // fixture was taken for another sheet, so the three fields an install
        // needs were filled in afterwards and are derived from the version id
        // rather than captured -- nothing here downloads, and a hash that looked
        // real would be the lie.
        //
        // Aimed at a NeoForge 1.21.1 pack, so the fabric builds in the fixture are
        // the ones the pack cannot run and the sheet shows both markings at once.
        val pageState = state("sodium").copy(
            versions = json.decodeFromString<List<ModrinthVersion>>(resource("iris.versions.json")).map { it.toBuild() },
            gameVersionTags = gameVersions,
            install = InstallOffer.Install("Industrial"),
            packMcVersion = "1.21.1",
            packLoader = "neoforge",
            packLoaders = ContentKind.entries.flatMap { loadersFor(it, "neoforge", "1.21.1") },
        )

        val png = renderOnEdt(width, 700) {
            NxThemed(Themes.default, dark = true) {
                Box(Modifier.fillMaxSize().background(NxColor.page).padding(14.dp)) {
                    NxSurface(kind = SurfaceKind.Card, modifier = Modifier.fillMaxSize()) {
                        VersionsPane(pageState, onOpenVersion = {}, onReload = {}, modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }
        Files.write(out, png.bytes)
        assertTrue(png.bytes.size > 20_000, "$name drew almost nothing (${png.bytes.size} bytes)")
    }

    /**
     * The changelog, on a project that ships each release twice.
     *
     * Iris publishes a fabric and a neoforge build of the same version with the
     * same notes, which is the case the repeat rule exists for: four entries, two
     * changes, and the text said once.
     */
    @Test
    fun `the changelog tab`() {
        val out = Path.of("build/render", "modpage-changelog.png")
        Files.createDirectories(out.parent)
        val pageState = state("sodium").copy(
            versions = json.decodeFromString<List<ModrinthVersion>>(resource("iris.versions.json")).map { it.toBuild() },
        )

        val png = renderOnEdt(900, 760) {
            NxThemed(Themes.default, dark = true) {
                Box(Modifier.fillMaxSize().background(NxColor.page).padding(14.dp)) {
                    NxSurface(kind = SurfaceKind.Card, modifier = Modifier.fillMaxSize()) {
                        ChangelogPane(pageState, onReload = {}, modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }
        Files.write(out, png.bytes)
        assertTrue(png.bytes.size > 20_000, "the changelog drew almost nothing (${png.bytes.size} bytes)")
    }

    /**
     * The gallery, on the pack gallery's own component.
     *
     * The point of the sheet is that there is nothing mod-specific to look at:
     * a project's shots are shots, and if this differs from a pack's strip then
     * one of the two has drifted.
     */
    @Test
    fun `the gallery tab`() {
        val out = Path.of("build/render", "modpage-gallery.png")
        Files.createDirectories(out.parent)
        val media = galleryMedia(project("essential").gallery.toGallery(), videos = false)
        assertTrue(media.isNotEmpty(), "the fixture carries no gallery to draw")

        val png = renderOnEdt(1000, 760) {
            NxThemed(Themes.default, dark = true) {
                Box(Modifier.fillMaxSize().background(NxColor.page).padding(14.dp)) {
                    NxSurface(kind = SurfaceKind.Card, modifier = Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxSize().padding(16.dp)) {
                            ImageGallery(media, Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }
        Files.write(out, png.bytes)
        assertTrue(png.bytes.size > 20_000, "the gallery drew almost nothing (${png.bytes.size} bytes)")
    }

    @Test fun `sodium, a full page`() = sheet("sodium", "modpage-sodium.png")

    @Test fun `essential, which declares three things`() = sheet("essential", "modpage-essential.png")

    @Test fun `cloth config, a four-line body`() = sheet("cloth-config", "modpage-cloth.png")

    /**
     * A jar the catalogue does not know, which is where every "unknown" on the
     * page is actually seen. A mock-up used to draw this sheet and hard-coded a
     * bare question mark into it, so the one view whose whole point was the
     * missing facts was showing a placeholder no widget would ever print.
     */
    @Test fun `a local jar, where the facts run out`() = sheet("cloth-config", "modpage-local.png", local = true)
}
