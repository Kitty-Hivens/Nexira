package dev.hivens.project.page

import dev.hivens.system.api.SystemApi
import dev.hivens.ui.nx.NxUi
import dev.hivens.catalogue.api.CatalogueApi
import dev.hivens.catalogue.kit.CatalogueKitModule
import dev.hivens.content.kit.ContentKitModule
import dev.hivens.i18n.api.I18nApi
import dev.hivens.look.icon.api.IconApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.motion.api.MotionApi
import dev.hivens.look.surface.api.SurfaceApi
import dev.hivens.media.api.MediaApi
import dev.hivens.pack.ui.kit.PackUiKitModule
import dev.hivens.pages.api.PagesApi
import dev.hivens.pages.api.ScreenContribution
import dev.hivens.pages.api.pageValue
import dev.hivens.project.page.api.ProjectPage
import dev.hivens.project.page.api.ProjectPageApi
import dev.hivens.projectbuild.page.api.ProjectBuildPageApi
import dev.hivens.module.api.CompiledModule
import dev.hivens.scope.KeyContribution
import dev.hivens.module.api.ModuleContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.module.api.ModuleStrings
import dev.hivens.widget.api.widgetsOf
import dev.hivens.module.ApiVersion
import dev.hivens.widget.model.WidgetKind

/**
 * A project's page as the application carries it: compiled in. It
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

    // The pages show it, and the kits draw it.
    override val requires: Map<String, ApiVersion> = mapOf(
        NxUi.ID to NxUi.VERSION,
        PagesApi.ID to PagesApi.VERSION,
        PackUiKitModule.ID to PackUiKitModule.version,
        ContentKitModule.ID to ContentKitModule.version,
        CatalogueKitModule.ID to CatalogueKitModule.version,
    )

    // Each read where it is brought in: the catalogue's page of the project, the page of one of its builds, the window's
    // video, the words by the language module and the look the kits read.
    override val uses: Map<String, ApiVersion> = mapOf(
        SystemApi.ID to SystemApi.VERSION,
        CatalogueApi.ID to CatalogueApi.VERSION,
        ProjectBuildPageApi.ID to ProjectBuildPageApi.VERSION,
        MediaApi.ID to MediaApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
        SurfaceApi.ID to SurfaceApi.VERSION,
        IconApi.ID to IconApi.VERSION,
    )

    override val contributions: List<ModuleContribution> = listOf(
        ScreenContribution(ProjectPage.Screen.value, "screen.${ProjectPage.Screen.value}", WidgetKind("screen.${ProjectPage.Screen.value}")),
        ProjectPageKeys,
        widgetsOf(projectPageWidgets),
    )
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
