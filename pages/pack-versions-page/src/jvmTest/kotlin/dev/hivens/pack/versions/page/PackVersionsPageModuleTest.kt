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
    }

    @Test
    fun `the screen is named and a restore says what it takes in every language the module ships`() {
        listOf("en", "ru", "de", "ja").forEach { tag ->
            val words = assertNotNull(PackVersionsPageModule.strings.tables[tag], tag)
            listOf(PackVersionsPageModule.name, "screen.pack.versions", "packVersionRestoreTitle").forEach { assertTrue(words[it].orEmpty().isNotBlank(), "$it in $tag") }
            // When the point was taken, the build the pack leaves and the one it goes back to.
            (0..2).forEach { assertTrue("{$it}" in words["packVersionRestoreBody"].orEmpty(), "argument $it in $tag") }
            // How many mods of the player's own stay under another loader, and which.
            assertTrue("{0" in words["packVersionsOwnMods"].orEmpty() && "{1}" in words["packVersionsOwnMods"].orEmpty(), tag)
        }
    }
}
