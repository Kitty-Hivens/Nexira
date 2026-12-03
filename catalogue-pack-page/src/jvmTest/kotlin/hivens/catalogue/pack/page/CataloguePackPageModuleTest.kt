package hivens.catalogue.pack.page

import hivens.catalogue.api.PackPageStatus
import hivens.catalogue.pack.page.api.CataloguePackPageApi
import hivens.pages.api.ScreenContribution
import hivens.widget.model.WidgetKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What the module brings: the page's API, the widgets its screen's slots hold, and their words. */
class CataloguePackPageModuleTest {

    private val parts = listOf("catalogue.pack.header", "catalogue.pack.tabs", "catalogue.pack.body")

    @Test
    fun `the module answers the page's API under the API's own id, and leaves its screen to the launcher`() {
        assertEquals(CataloguePackPageApi.ID, CataloguePackPageModule.id)
        assertEquals(mapOf(CataloguePackPageApi.ID to CataloguePackPageApi.VERSION), CataloguePackPageModule.provides)
        assertEquals(setOf("hivens.catalogue.pack.page.api"), CataloguePackPageModule.apiPackages.getValue(CataloguePackPageApi.ID))
        assertTrue(CataloguePackPageModule.contributions.none { it is ScreenContribution })
    }

    @Test
    fun `the module brings the widgets the screen's slots hold, each reading the page it is drawn on`() {
        assertEquals(parts.map(::WidgetKind).toSet(), CataloguePackPageModule.widgets.all().keys)
        parts.forEach { assertEquals(listOf(CataloguePackPageSource.id), assertNotNull(CataloguePackPageModule.widgets[WidgetKind(it)]).needs, it) }
    }

    @Test
    fun `the module and its widgets are named in every language it ships`() {
        val keys = listOf(CataloguePackPageModule.name) + parts.map { "widget.$it" }
        listOf("en", "ru", "de", "ja").forEach { tag ->
            val words = assertNotNull(CataloguePackPageModule.strings.tables[tag], tag)
            keys.forEach { assertTrue(words[it].orEmpty().isNotBlank(), "$it in $tag") }
        }
    }

    @Test
    fun `the sample page the palette draws is a loaded pack, with no window's player behind it`() {
        val sample = sampleCataloguePackPage()
        assertTrue(sample.detail is PackPageStatus.Loaded)
        assertNull(sample.host)
    }
}
