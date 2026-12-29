package dev.hivens.launcher.platform

import dev.hivens.update.sets.SetHandOff
import kotlin.test.Test
import kotlin.test.assertEquals

class AppRelauncherTest {

    @Test
    fun `a restart from inside a set leaves the set's name out, so the installed launcher decides again`() {
        val environment = mutableMapOf(
            SetHandOff.IN_SET_ENV to "2.5.1-88fc1ef7d0ab",
            SetHandOff.DECIDED_ENV to "1",
            "NEXIRA_RECOVERY" to "1",
            "APPIMAGE" to "/home/player/Nexira.AppImage",
            "HOME" to "/home/player",
        )

        AppRelauncher.freshStart(environment)

        assertEquals(mapOf("APPIMAGE" to "/home/player/Nexira.AppImage", "HOME" to "/home/player"), environment)
    }
}
