package dev.hivens.pack.versions.page.api

import dev.hivens.pack.page.api.PackPage
import dev.hivens.widget.model.ApiVersion
import kotlin.test.Test
import kotlin.test.assertEquals

class PackVersionsPageApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.packVersionsPageApi")) { "the build did not pass nexira.packVersionsPageApi" }
        assertEquals(PackVersionsPageApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `the page is shown as the screen it has always been`() {
        assertEquals("pack.versions", PackVersionsPage.Screen.value)
    }

    @Test
    fun `the builds page is opened on the pack page's value`() {
        val show = PackVersionsPage.show("pack-1")
        assertEquals(PackVersionsPage.Screen, show.screen)
        assertEquals(PackPage.Pack.json("pack-1"), show.values[PackPage.PACK_ID])
    }
}
