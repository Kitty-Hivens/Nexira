package dev.hivens.projectbuild.page

import dev.hivens.widget.api.widgets
import dev.hivens.pages.api.ScreenContribution
import dev.hivens.project.page.api.ProjectPageApi
import dev.hivens.projectbuild.page.api.ProjectBuildPage
import dev.hivens.projectbuild.page.api.ProjectBuildPageApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** What the module brings: the build's screen and the widget that draws it, and its page API. */
class ProjectBuildPageModuleTest {

    @Test
    fun `the module contributes the build's screen, drawn by its own widget`() {
        val screen = ProjectBuildPageModule.contributions.filterIsInstance<ScreenContribution>().single()
        assertEquals(ProjectBuildPage.Screen.value, screen.id)
        val widget = assertNotNull(ProjectBuildPageModule.widgets[screen.kind])
        assertFalse(widget.removable)
        assertEquals(listOf(screen.kind), ProjectBuildPageModule.widgets.all().keys.toList())
    }

    @Test
    fun `the module answers the build page's API under the API's own id, and requires the project page it belongs to`() {
        assertEquals(ProjectBuildPageApi.ID, ProjectBuildPageModule.id)
        assertEquals(mapOf(ProjectBuildPageApi.ID to ProjectBuildPageApi.VERSION), ProjectBuildPageModule.provides)
        assertEquals(setOf("dev.hivens.projectbuild.page.api"), ProjectBuildPageModule.apiPackages.getValue(ProjectBuildPageApi.ID))
        assertTrue(ProjectPageApi.ID in ProjectBuildPageModule.requires)
    }

    @Test
    fun `the screen is named in every language the module ships`() {
        listOf("en", "ru", "de", "ja").forEach { tag ->
            val words = assertNotNull(ProjectBuildPageModule.strings.tables[tag], tag)
            listOf(ProjectBuildPageModule.name, "screen.project.build").forEach { assertTrue(words[it].orEmpty().isNotBlank(), "$it in $tag") }
        }
    }
}
