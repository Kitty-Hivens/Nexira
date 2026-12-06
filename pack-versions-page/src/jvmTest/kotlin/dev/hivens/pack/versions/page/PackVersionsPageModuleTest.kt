package dev.hivens.pack.versions.page

import dev.hivens.widget.api.widgets
import dev.hivens.pack.versions.page.api.PackVersionsPage
import dev.hivens.pack.versions.page.api.PackVersionsPageApi
import dev.hivens.pages.api.ScreenContribution
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** What the module brings: the builds' screen and the widget that draws it, and its page API. */
class PackVersionsPageModuleTest {

    @Test
    fun `the module contributes the builds' screen, drawn by its own widget`() {
        val screen = PackVersionsPageModule.contributions.filterIsInstance<ScreenContribution>().single()
        assertEquals(PackVersionsPage.Screen.value, screen.id)
        val widget = assertNotNull(PackVersionsPageModule.widgets[screen.kind])
        assertFalse(widget.removable)
        assertEquals(listOf(screen.kind), PackVersionsPageModule.widgets.all().keys.toList())
    }

    @Test
    fun `the module answers the builds' page API under the API's own id`() {
        assertEquals(PackVersionsPageApi.ID, PackVersionsPageModule.id)
        assertEquals(mapOf(PackVersionsPageApi.ID to PackVersionsPageApi.VERSION), PackVersionsPageModule.provides)
        assertEquals(setOf("dev.hivens.pack.versions.page.api"), PackVersionsPageModule.apiPackages.getValue(PackVersionsPageApi.ID))
    }

    @Test
    fun `the screen is named in every language the module ships`() {
        listOf("en", "ru", "de", "ja").forEach { tag ->
            val words = assertNotNull(PackVersionsPageModule.strings.tables[tag], tag)
            listOf(PackVersionsPageModule.name, "screen.pack.versions").forEach { assertTrue(words[it].orEmpty().isNotBlank(), "$it in $tag") }
        }
    }
}
