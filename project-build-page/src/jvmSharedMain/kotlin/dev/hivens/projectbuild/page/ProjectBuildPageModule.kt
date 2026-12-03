package dev.hivens.projectbuild.page

import dev.hivens.catalogue.api.CatalogueApi
import dev.hivens.catalogue.kit.CatalogueKitModule
import dev.hivens.content.kit.ContentKitModule
import dev.hivens.i18n.api.I18nApi
import dev.hivens.look.icon.api.IconApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.surface.api.SurfaceApi
import dev.hivens.pack.ui.kit.PackUiKitModule
import dev.hivens.pages.api.PagesApi
import dev.hivens.pages.api.ScreenContribution
import dev.hivens.pages.api.pageValue
import dev.hivens.project.page.api.ProjectPageApi
import dev.hivens.projectbuild.page.api.ProjectBuildPage
import dev.hivens.projectbuild.page.api.ProjectBuildPageApi
import dev.hivens.widget.api.CompiledModule
import dev.hivens.widget.api.KeyContribution
import dev.hivens.widget.api.ModuleContribution
import dev.hivens.widget.api.ModuleKeys
import dev.hivens.widget.api.ModuleStrings
import dev.hivens.widget.api.WidgetRegistry
import dev.hivens.widget.model.ApiVersion
import dev.hivens.widget.model.WidgetKind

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
