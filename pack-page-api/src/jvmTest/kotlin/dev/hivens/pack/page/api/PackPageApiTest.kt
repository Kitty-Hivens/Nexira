package dev.hivens.pack.page.api

import dev.hivens.widget.model.ApiVersion
import kotlin.test.Test
import kotlin.test.assertEquals

class PackPageApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.packPageApi")) { "the build did not pass nexira.packPageApi" }
        assertEquals(PackPageApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `the page is shown as the screen it has always been`() {
        assertEquals("pack", PackPage.Screen.value)
    }

    @Test
    fun `a pack's page carries the pack's id`() {
        val show = PackPage.show("pack-1")
        assertEquals(PackPage.Screen, show.screen)
        assertEquals(PackPage.Pack.json("pack-1"), show.values[PackPage.PACK_ID])
    }
}
