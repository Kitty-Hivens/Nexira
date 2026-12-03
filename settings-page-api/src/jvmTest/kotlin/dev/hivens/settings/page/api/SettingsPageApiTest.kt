package dev.hivens.settings.page.api

import dev.hivens.widget.model.ApiVersion
import kotlin.test.Test
import kotlin.test.assertEquals

class SettingsPageApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.settingsPageApi")) { "the build did not pass nexira.settingsPageApi" }
        assertEquals(SettingsPageApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `the page is shown as the screen it has always been`() {
        assertEquals("settings", SettingsPage.Screen.value)
    }
}
