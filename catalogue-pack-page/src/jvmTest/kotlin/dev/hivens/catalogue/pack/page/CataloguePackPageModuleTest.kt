package dev.hivens.catalogue.pack.page

import dev.hivens.widget.api.widgets
import dev.hivens.catalogue.api.PackPageStatus
import dev.hivens.catalogue.pack.page.api.CataloguePackPage
import dev.hivens.catalogue.pack.page.api.CataloguePackPageApi
import dev.hivens.pages.api.ScreenContribution
import dev.hivens.widget.model.WidgetKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** What the module brings: the page's API, the widgets its screen's slots hold, and their words. */
class CataloguePackPageModuleTest {

    private val parts = listOf("catalogue.pack.header", "catalogue.pack.tabs", "catalogue.pack.body")

    @Test
    fun `the module answers the page's API under the API's own id, and contributes its screen`() {
        assertEquals(CataloguePackPageApi.ID, CataloguePackPageModule.id)
        assertEquals(mapOf(CataloguePackPageApi.ID to CataloguePackPageApi.VERSION), CataloguePackPageModule.provides)
        assertEquals(setOf("dev.hivens.catalogue.pack.page.api"), CataloguePackPageModule.apiPackages.getValue(CataloguePackPageApi.ID))
        val screen = CataloguePackPageModule.contributions.filterIsInstance<ScreenContribution>().single()
        assertEquals(CataloguePackPage.Screen.value, screen.id)
        assertEquals(WidgetKind("screen.catalogue.pack"), screen.kind)
    }

    @Test
    fun `the module brings its screen and the widgets the screen's slots hold, each reading the page it is drawn on`() {
        assertEquals((parts + "screen.catalogue.pack").map(::WidgetKind).toSet(), CataloguePackPageModule.widgets.all().keys)
        parts.forEach { assertEquals(listOf(CataloguePackPageSource.id), assertNotNull(CataloguePackPageModule.widgets[WidgetKind(it)]).needs, it) }
    }

    @Test
    fun `the module, its screen and its widgets are named in every language it ships`() {
        val keys = listOf(CataloguePackPageModule.name, "screen.catalogue.pack") + parts.map { "widget.$it" }
        listOf("en", "ru", "de", "ja").forEach { tag ->
            val words = assertNotNull(CataloguePackPageModule.strings.tables[tag], tag)
            keys.forEach { assertTrue(words[it].orEmpty().isNotBlank(), "$it in $tag") }
        }
    }

    @Test
    fun `the sample page the palette draws is a loaded pack`() {
        assertTrue(sampleCataloguePackPage().detail is PackPageStatus.Loaded)
    }
}
