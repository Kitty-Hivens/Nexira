package dev.hivens.launch

import dev.hivens.launch.api.LaunchView
import dev.hivens.packs.api.InstanceWork
import kotlin.test.Test
import kotlin.test.assertEquals

/** What a widget reads of a launch: words and numbers, never the handle the process is held by. */
class LaunchViewTest {

    @Test
    fun `the launch reads as words, its handle left in the engine`() {
        assertEquals(LaunchView.Preparing("jvm", 0.5f), LaunchState.Prepare(PrepareStage.JVM, 0.5f).toView())
        assertEquals(LaunchView.Failed("exit-code", "137"), LaunchState.Error(LaunchError.ExitCode(137)).toView())
        assertEquals(LaunchView.Failed("busy", "content-update"), LaunchState.Error(LaunchError.InstanceBusy(InstanceWork.ContentUpdate)).toView())
        assertEquals(LaunchView.Failed("no-natives"), LaunchState.Error(LaunchError.NoNatives).toView())
        assertEquals(LaunchView.Failed("two-factor-expired"), LaunchState.Error(LaunchError.TwoFactorExpired).toView())
    }
}
