package dev.hivens.wardrobe.page.api

import dev.hivens.widget.model.ApiVersion
import kotlin.test.Test
import kotlin.test.assertEquals

class WardrobePageApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.wardrobePageApi")) { "the build did not pass nexira.wardrobePageApi" }
        assertEquals(WardrobePageApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `the page is shown as the screen it has always been`() {
        assertEquals("wardrobe", WardrobePage.Screen.value)
    }
}
