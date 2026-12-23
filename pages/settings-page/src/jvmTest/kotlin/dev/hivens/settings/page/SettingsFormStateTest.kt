package dev.hivens.settings.page

import dev.hivens.core.data.SettingsData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SettingsFormStateTest {

    // The page keeps no copy of what a module owns, so a save of it leaves the module's fields as the file holds them.
    @Test
    fun `a save keeps what the packs module wrote of its own settings`() {
        val written = SettingsData(autoUpdatePacks = false, amberUpdatePolicy = "Hold")
        val merged = SettingsFormState(SettingsData()).mergeInto(written)
        assertFalse(merged.autoUpdatePacks)
        assertEquals("Hold", merged.amberUpdatePolicy)
    }

    // Whose frame the window wears is the interface document's. The old switch stays in the file for an older build,
    // and a save from the settings screen keeps whatever it holds.
    @Test
    fun `a save keeps the old title bar switch as the file holds it`() {
        val form = SettingsFormState(SettingsData())
        assertFalse(form.mergeInto(SettingsData(useCustomChrome = false)).useCustomChrome)
        assertTrue(form.mergeInto(SettingsData(useCustomChrome = true)).useCustomChrome)
    }

    @Test
    fun `auth-mechanism toggles seed and round-trip with their distinct defaults`() {
        // Network agent defaults ON, SC authlib swap defaults OFF.
        val form = SettingsFormState(SettingsData())
        assertTrue(form.useNetworkAgent, "network agent seeds ON")

        form.useNetworkAgent = false

        val merged = form.mergeInto(SettingsData())
        assertFalse(merged.useNetworkAgent)
    }
}
