package dev.hivens.settings.page

import dev.hivens.core.data.AmberUpdatePolicy
import dev.hivens.core.data.SettingsData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SettingsFormStateTest {

    @Test
    fun `amber policy seeds from settings and round-trips through mergeInto`() {
        val form = SettingsFormState(SettingsData())
        assertEquals(AmberUpdatePolicy.Ask, form.amberUpdatePolicy, "the cautious default seeds")

        form.amberUpdatePolicy = AmberUpdatePolicy.Hold
        assertEquals(AmberUpdatePolicy.Hold, form.mergeInto(SettingsData()).amberUpdatePolicy)

        form.amberUpdatePolicy = AmberUpdatePolicy.SnapshotThenApply
        assertEquals(
            AmberUpdatePolicy.SnapshotThenApply,
            form.mergeInto(SettingsData(amberUpdatePolicy = AmberUpdatePolicy.Hold)).amberUpdatePolicy,
        )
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
        assertFalse(form.useSmartycraftAuthLib, "SC authlib swap seeds OFF")

        form.useNetworkAgent = false
        form.useSmartycraftAuthLib = true

        val merged = form.mergeInto(SettingsData())
        assertFalse(merged.useNetworkAgent)
        assertTrue(merged.useSmartycraftAuthLib)
    }
}
