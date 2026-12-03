package dev.hivens.theme.picker.page.api

import dev.hivens.widget.model.ApiVersion
import kotlin.test.Test
import kotlin.test.assertEquals

class ThemePickerPageApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.themePickerPageApi")) { "the build did not pass nexira.themePickerPageApi" }
        assertEquals(ThemePickerPageApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `the page is shown as the screen it has always been`() {
        assertEquals("theme.picker", ThemePickerPage.Screen.value)
    }
}
