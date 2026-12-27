package dev.hivens.pack.ui.kit

import dev.hivens.launch.LaunchBlock
import dev.hivens.launch.LaunchControlMode
import dev.hivens.packs.api.PackLaunch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What a pack's launch leaves its control to do. */
class LaunchControlTest {

    @Test
    fun `a launch held at the sign-in can be stopped, and one on its way is waited on`() {
        assertEquals(LaunchControlMode.Wait, PackLaunch.Preparing.controlMode(heldAtSignIn = false))
        assertEquals(LaunchControlMode.Stop, PackLaunch.Preparing.controlMode(heldAtSignIn = true))
    }

    @Test
    fun `a sign-in changes nothing for a pack whose launch is not at it`() {
        val expected = mapOf(
            null to LaunchControlMode.Play,
            PackLaunch.Failed to LaunchControlMode.Play,
            PackLaunch.Downloading(0.5f) to LaunchControlMode.Wait,
            PackLaunch.Stopping to LaunchControlMode.Wait,
            PackLaunch.Running to LaunchControlMode.Stop,
        )
        for ((launch, mode) in expected) for (held in listOf(false, true)) assertEquals(mode, launch.controlMode(held), "$launch")
    }

    @Test
    fun `with nobody signed in the control names who the pack is played with, where that is known`() {
        for (language in listOf("en", "ru", "de", "ja")) {
            val s = kitStrings(language)
            val named = LaunchBlock.NoIdentity.label(s, "The Server")
            assertTrue("The Server" in named && "{0}" !in named, "$language: $named")
            val general = LaunchBlock.NoIdentity.label(s, null)
            assertFalse(general == "packDetailPlayLoginRequired" || general == named, "$language: $general")
        }
    }

    @Test
    fun `stopping a launch is worded apart from leaving a game, in every shipped language`() {
        for (language in listOf("en", "ru", "de", "ja")) {
            val s = kitStrings(language)
            assertEquals(3, setOf(s.text("packPlayCancel"), s.text("packPlayExit"), "packPlayCancel").size, language)
        }
    }
}
