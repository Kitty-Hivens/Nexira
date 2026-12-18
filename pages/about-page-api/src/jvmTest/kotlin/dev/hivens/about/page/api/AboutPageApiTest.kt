package dev.hivens.about.page.api

import dev.hivens.module.ApiVersion
import kotlin.test.Test
import kotlin.test.assertEquals

class AboutPageApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.aboutPageApi")) { "the build did not pass nexira.aboutPageApi" }
        assertEquals(AboutPageApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `the page is shown as the screen it has always been`() {
        assertEquals("about", AboutPage.Screen.value)
        assertEquals("licenses", AboutPage.Licenses.value)
    }
}
