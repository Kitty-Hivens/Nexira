package hivens.projectbuild.page.api

import hivens.catalogue.api.CatalogueBuildRef
import hivens.catalogue.api.ProjectTarget
import hivens.pages.api.PageValue
import hivens.pages.api.ScreenId
import hivens.pages.api.Show
import hivens.project.page.api.ProjectPage
import hivens.widget.model.ApiVersion

/**
 * The API of one build of a project: what another module compiles against to open it ([ProjectBuildPage]). Answered by
 * the module that brings the page, which a document brings in by [ID].
 */
object ProjectBuildPageApi {
    /** What a manifest names this API by, and what a document names the module by to bring it in. */
    const val ID: String = "nexira.project.build.page"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a screen, a value or its type.
     * Module builds stamp their manifests from the `nexira.projectBuildPageApi` Gradle property, which a test holds
     * equal to this.
     */
    val VERSION: ApiVersion = ApiVersion(1, 0)
}

 /**
  * One build of a project: what it runs on, what it needs, what changed and which files it ships. The screen it is
  * shown as, the values it is opened with and how to open it.
  */
object ProjectBuildPage {
    /** The screen the page is shown as. */
    val Screen: ScreenId = ScreenId("project.build")

    const val BUILD_ID: String = "catalogue.page.build"

    /** The build of the project page's project the page is about. */
    val Build: PageValue<CatalogueBuildRef> = PageValue(BUILD_ID, CatalogueBuildRef.serializer())

    /**
     * The build [versionId] of the project [target], numbered [versionNumber] for whoever names the page before it
     * reads.
     */
    fun show(target: ProjectTarget, versionId: String, versionNumber: String): Show =
        Show(Screen, mapOf(ProjectPage.Project.of(target), Build.of(CatalogueBuildRef(versionId, versionNumber))))
}
