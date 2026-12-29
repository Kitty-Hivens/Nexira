package dev.hivens.settings.page

import dev.hivens.launch.api.LaunchView
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DataMoveTest {

    @Test
    fun `the data is not moved while a game is up or on its way`() {
        for (busy in listOf(LaunchView.Running, LaunchView.Stopping, LaunchView.Preparing("sync", 0.2f))) assertTrue(busy.holdsTheData(), "$busy")
        for (free in listOf(null, LaunchView.Idle, LaunchView.Failed("exit-code", "1"))) assertFalse(free.holdsTheData(), "$free")
    }
}
