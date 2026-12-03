package hivens.project.page

import hivens.catalogue.api.CatalogueApi
import hivens.catalogue.kit.CatalogueKitModule
import hivens.content.kit.ContentKitModule
import hivens.i18n.api.I18nApi
import hivens.look.icon.api.IconApi
import hivens.look.manager.api.LookApi
import hivens.look.motion.api.MotionApi
import hivens.look.surface.api.SurfaceApi
import hivens.pack.ui.kit.PackUiKitModule
import hivens.pages.api.PagesApi
import hivens.pages.api.ScreenContribution
import hivens.pages.api.pageValue
import hivens.project.page.api.ProjectPage
import hivens.project.page.api.ProjectPageApi
import hivens.projectbuild.page.api.ProjectBuildPageApi
import hivens.widget.api.CompiledModule
import hivens.widget.api.KeyContribution
import hivens.widget.api.ModuleContribution
import hivens.widget.api.ModuleKeys
import hivens.widget.api.ModuleStrings
import hivens.widget.api.WidgetRegistry
import hivens.widget.model.ApiVersion
import hivens.widget.model.WidgetKind

/**
 * A project's page as the application carries it: compiled in, and brought in by a document that names [ID]. It
 * contributes the project's screen to the pages, drawn by its widget `screen.project` with the header, the tabs and the
 * pane in its slots, and answers the project page's API: it declares the value the page is opened with and the page it
 * hands its own widgets.
 */
object ProjectPageModule : CompiledModule {
    const val ID: String = ProjectPageApi.ID

    override val id: String = ID
    override val name: String = "project.page.name"
    override val strings: ModuleStrings = ModuleStrings.resources(ProjectPageModule::class.java, ID)
    override val provides: Map<String, ApiVersion> = mapOf(ProjectPageApi.ID to ProjectPageApi.VERSION)
    override val apiPackages: Map<String, Set<String>> =
        mapOf(ProjectPageApi.ID to setOf(ProjectPageApi::class.java.name.substringBeforeLast('.')))

    // The pages show it, and the kits draw it.
    override val requires: Map<String, ApiVersion> = mapOf(
        PagesApi.ID to PagesApi.VERSION,
        PackUiKitModule.ID to PackUiKitModule.version,
        ContentKitModule.ID to ContentKitModule.version,
        CatalogueKitModule.ID to CatalogueKitModule.version,
    )

    // Each read where it is brought in: the catalogue's page of the project, the page of one of its builds, the words by
    // the language module and the look the kits read.
    override val uses: Map<String, ApiVersion> = mapOf(
        CatalogueApi.ID to CatalogueApi.VERSION,
        ProjectBuildPageApi.ID to ProjectBuildPageApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
        SurfaceApi.ID to SurfaceApi.VERSION,
        IconApi.ID to IconApi.VERSION,
    )

    override val contributions: List<ModuleContribution> = listOf(
        ScreenContribution(ProjectPage.Screen.value, "screen.${ProjectPage.Screen.value}", WidgetKind("screen.${ProjectPage.Screen.value}")),
        ProjectPageKeys,
    )
    override val widgets: WidgetRegistry get() = projectPageWidgets
}

/** The page's keys: the project it is opened on, read on the page, and the page it hands its own widgets, on that page and nowhere else. */
private object ProjectPageKeys : KeyContribution {
    override val id: String = "project.page.keys"
    override val label: String = "Project page"

    override fun declare(keys: ModuleKeys) {
        keys.owned(ProjectPageSource, ::sampleProjectPage)
        keys.pageValue(ProjectPage.Project)
    }
}
