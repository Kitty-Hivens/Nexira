package dev.hivens.project.page.api

import dev.hivens.catalogue.api.ProjectRef
import dev.hivens.catalogue.api.ProjectTarget
import dev.hivens.module.ApiVersion
import kotlin.test.Test
import kotlin.test.assertEquals

class ProjectPageApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.projectPageApi")) { "the build did not pass nexira.projectPageApi" }
        assertEquals(ProjectPageApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `the page is shown as the screen it has always been`() {
        assertEquals("project", ProjectPage.Screen.value)
    }

    @Test
    fun `a project's page carries its target`() {
        val target = ProjectTarget.Catalogue(ProjectRef("Listed", "sample"))
        val show = ProjectPage.show(target)
        assertEquals(ProjectPage.Screen, show.screen)
        assertEquals(ProjectPage.Project.json(target), show.values[ProjectPage.PROJECT_ID])
    }
}
