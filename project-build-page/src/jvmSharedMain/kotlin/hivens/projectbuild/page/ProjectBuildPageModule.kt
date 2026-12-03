package hivens.projectbuild.page

import hivens.catalogue.api.CatalogueApi
import hivens.catalogue.kit.CatalogueKitModule
import hivens.content.kit.ContentKitModule
import hivens.i18n.api.I18nApi
import hivens.look.icon.api.IconApi
import hivens.look.manager.api.LookApi
import hivens.look.surface.api.SurfaceApi
import hivens.pack.ui.kit.PackUiKitModule
import hivens.pages.api.PagesApi
import hivens.pages.api.ScreenContribution
import hivens.pages.api.pageValue
import hivens.project.page.api.ProjectPageApi
import hivens.projectbuild.page.api.ProjectBuildPage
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
 * One build of a project as a page, as the application carries it: compiled in, and brought in by a document that
 * names [ID]. It contributes the build's screen to the pages, drawn by its widget `screen.project.build`, and answers
 * the build page's API: it declares the build the page is opened with. The project the build belongs to is the project
 * page's value, which that page declares, so it requires the project page.
 */
object ProjectBuildPageModule : CompiledModule {
    const val ID: String = ProjectBuildPageApi.ID

    override val id: String = ID
    override val name: String = "project.build.page.name"
    override val strings: ModuleStrings = ModuleStrings.resources(ProjectBuildPageModule::class.java, ID)
    override val provides: Map<String, ApiVersion> = mapOf(ProjectBuildPageApi.ID to ProjectBuildPageApi.VERSION)
    override val apiPackages: Map<String, Set<String>> =
        mapOf(ProjectBuildPageApi.ID to setOf(ProjectBuildPageApi::class.java.name.substringBeforeLast('.')))

    // The pages show it, the project page declares the project it is about, and the kits draw it.
    override val requires: Map<String, ApiVersion> = mapOf(
        PagesApi.ID to PagesApi.VERSION,
        ProjectPageApi.ID to ProjectPageApi.VERSION,
        PackUiKitModule.ID to PackUiKitModule.version,
        ContentKitModule.ID to ContentKitModule.version,
        CatalogueKitModule.ID to CatalogueKitModule.version,
    )

    // Each read where it is brought in: the catalogue's page of the build, the words by the language module and the look
    // the kits read.
    override val uses: Map<String, ApiVersion> = mapOf(
        CatalogueApi.ID to CatalogueApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        SurfaceApi.ID to SurfaceApi.VERSION,
        IconApi.ID to IconApi.VERSION,
    )

    override val contributions: List<ModuleContribution> = listOf(
        ScreenContribution(ProjectBuildPage.Screen.value, "screen.${ProjectBuildPage.Screen.value}", WidgetKind("screen.${ProjectBuildPage.Screen.value}")),
        ProjectBuildPageKeys,
    )
    override val widgets: WidgetRegistry get() = projectBuildPageWidgets
}

/** The page's own key: the build it is opened on, a value of the page, read on the page. */
private object ProjectBuildPageKeys : KeyContribution {
    override val id: String = "project.build.page.keys"
    override val label: String = "Build page"

    override fun declare(keys: ModuleKeys) {
        keys.pageValue(ProjectBuildPage.Build)
    }
}
