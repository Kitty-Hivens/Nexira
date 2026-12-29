package dev.hivens.projectbuild.page.api

import dev.hivens.catalogue.api.CatalogueBuildRef
import dev.hivens.catalogue.api.ProjectRef
import dev.hivens.catalogue.api.ProjectTarget
import dev.hivens.project.page.api.ProjectPage
import dev.hivens.module.ApiVersion
import kotlin.test.Test
import kotlin.test.assertEquals

class ProjectBuildPageApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.projectBuildPageApi")) { "the build did not pass nexira.projectBuildPageApi" }
        assertEquals(ProjectBuildPageApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `the page is shown as the screen it has always been`() {
        assertEquals("project.build", ProjectBuildPage.Screen.value)
    }

    @Test
    fun `a build's page carries its project and its build`() {
        val target = ProjectTarget.Catalogue(ProjectRef("Listed", "sample"))
        val show = ProjectBuildPage.show(target, "v1", "1.0")
        assertEquals(ProjectBuildPage.Screen, show.screen)
        assertEquals(ProjectPage.Project.json(target), show.values[ProjectPage.PROJECT_ID])
        assertEquals(ProjectBuildPage.Build.json(CatalogueBuildRef("v1", "1.0")), show.values[ProjectBuildPage.BUILD_ID])
    }
}
