package dev.hivens.theme.picker.page

import dev.hivens.widget.api.widgets
import dev.hivens.theme.picker.page.api.ThemePickerPage
import dev.hivens.theme.picker.page.api.ThemePickerPageApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** What the module brings: the picker's screen, as the pages look it up, and the page API it answers. */
class ThemePickerPageModuleTest {

    @Test
    fun `the module brings the widget the pages draw the picker's screen with, its three slots and none in the palette`() {
        val widget = ThemePickerPageModule.widgets.all().values.single()
        assertEquals("screen.${ThemePickerPage.Screen.value}", widget.kind.value)
        assertEquals(listOf("header", "grid", "preview"), widget.slots.map { it.value })
        assertFalse(widget.removable)
    }

    @Test
    fun `the module answers the picker's page API under the API's own id`() {
        assertEquals(ThemePickerPageApi.ID, ThemePickerPageModule.id)
        assertEquals(mapOf(ThemePickerPageApi.ID to ThemePickerPageApi.VERSION), ThemePickerPageModule.provides)
        assertEquals(setOf("dev.hivens.theme.picker.page.api"), ThemePickerPageModule.apiPackages.getValue(ThemePickerPageApi.ID))
    }
}
