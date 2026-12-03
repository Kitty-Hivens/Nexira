package dev.hivens.project.page.api

import dev.hivens.catalogue.api.ProjectTarget
import dev.hivens.pages.api.PageValue
import dev.hivens.pages.api.ScreenId
import dev.hivens.pages.api.Show
import dev.hivens.widget.model.ApiVersion

/**
 * The API of a project's page: what another module compiles against to open it ([ProjectPage]). Answered by the module
 * that brings the page, which a document brings in by [ID].
 */
object ProjectPageApi {
    /** What a manifest names this API by, and what a document names the module by to bring it in. */
    const val ID: String = "nexira.project.page"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a screen, a value or its type.
     * Module builds stamp their manifests from the `nexira.projectPageApi` Gradle property, which a test holds equal to
     * this.
     *
     * 2.0: the API moved into the package dev.hivens, beside the domain the project has.
     */
    val VERSION: ApiVersion = ApiVersion(2, 0)
}

/** A project's page: the screen it is shown as, the values it is opened with and how to open it. */
object ProjectPage {
    /** The screen the page is shown as. */
    val Screen: ScreenId = ScreenId("project")

    const val PROJECT_ID: String = "catalogue.page.project"

    /**
     * The project the page is about. A target rather than an id, so a file the catalogue never indexed has a page too.
     */
    val Project: PageValue<ProjectTarget> = PageValue(PROJECT_ID, ProjectTarget.serializer())

    /** The page of the project [target]. */
    fun show(target: ProjectTarget): Show = Show(Screen, mapOf(Project.of(target)))
}
