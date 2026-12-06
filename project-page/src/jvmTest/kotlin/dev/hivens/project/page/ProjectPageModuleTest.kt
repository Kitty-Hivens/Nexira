package dev.hivens.project.page

import dev.hivens.widget.api.widgets
import dev.hivens.pages.api.ScreenContribution
import dev.hivens.project.page.api.ProjectPage
import dev.hivens.project.page.api.ProjectPageApi
import dev.hivens.widget.model.WidgetKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** What the module brings: the project's screen and the widget that draws it, the widgets in its slots, and its page API. */
class ProjectPageModuleTest {

    private val parts = listOf("project.header", "project.tabs", "project.body")

    @Test
    fun `the module contributes the project's screen, drawn by its own widget that hands its slots the page`() {
        val screen = ProjectPageModule.contributions.filterIsInstance<ScreenContribution>().single()
        assertEquals(ProjectPage.Screen.value, screen.id)
        val widget = assertNotNull(ProjectPageModule.widgets[screen.kind])
        assertEquals(listOf("header", "body"), widget.slots.map { it.value })
        assertEquals(listOf(ProjectPageSource.id), widget.hands)
        assertFalse(widget.removable)
        parts.forEach { assertEquals(listOf(ProjectPageSource.id), assertNotNull(ProjectPageModule.widgets[WidgetKind(it)]).needs, it) }
    }

    @Test
    fun `the module answers the project page's API under the API's own id`() {
        assertEquals(ProjectPageApi.ID, ProjectPageModule.id)
        assertEquals(mapOf(ProjectPageApi.ID to ProjectPageApi.VERSION), ProjectPageModule.provides)
        assertEquals(setOf("dev.hivens.project.page.api"), ProjectPageModule.apiPackages.getValue(ProjectPageApi.ID))
    }

    @Test
    fun `the screen and the widgets are named in every language the module ships`() {
        val keys = listOf(ProjectPageModule.name, "screen.project") + parts.map { "widget.$it" }
        listOf("en", "ru", "de", "ja").forEach { tag ->
            val words = assertNotNull(ProjectPageModule.strings.tables[tag], tag)
            keys.forEach { assertTrue(words[it].orEmpty().isNotBlank(), "$it in $tag") }
        }
    }
}
