package dev.hivens.browse.page.api

import dev.hivens.widget.model.ApiVersion
import kotlin.test.Test
import kotlin.test.assertEquals

class BrowsePageApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.browsePageApi")) { "the build did not pass nexira.browsePageApi" }
        assertEquals(BrowsePageApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `the page is shown as the screen it has always been`() {
        assertEquals("browse", BrowsePage.Screen.value)
    }

    @Test
    fun `a browse into a pack carries the pack it was opened from`() {
        val show = BrowsePage.into("pack-1")
        assertEquals(BrowsePage.Screen, show.screen)
        assertEquals(BrowsePage.Into.json("pack-1"), show.values[BrowsePage.INTO_ID])
    }
}
