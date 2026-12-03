package dev.hivens.catalogue.pack.page.api

import dev.hivens.catalogue.api.CataloguePackRef
import dev.hivens.widget.model.ApiVersion
import kotlin.test.Test
import kotlin.test.assertEquals

class CataloguePackPageApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.cataloguePackPageApi")) { "the build did not pass nexira.cataloguePackPageApi" }
        assertEquals(CataloguePackPageApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `the page is shown as the screen it has always been`() {
        assertEquals("catalogue.pack", CataloguePackPage.Screen.value)
    }

    @Test
    fun `a catalogue pack's page carries its source and id`() {
        val show = CataloguePackPage.show("Mirror", "pack-1")
        assertEquals(CataloguePackPage.Screen, show.screen)
        assertEquals(CataloguePackPage.Pack.json(CataloguePackRef("Mirror", "pack-1")), show.values[CataloguePackPage.PACK_ID])
    }
}
