package dev.hivens.profile.page.api

import dev.hivens.widget.model.ApiVersion
import kotlin.test.Test
import kotlin.test.assertEquals

class ProfilePageApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.profilePageApi")) { "the build did not pass nexira.profilePageApi" }
        assertEquals(ProfilePageApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `the page is shown as the screen it has always been`() {
        assertEquals("profile", ProfilePage.Screen.value)
    }
}
