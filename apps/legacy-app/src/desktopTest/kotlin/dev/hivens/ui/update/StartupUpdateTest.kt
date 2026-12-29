package dev.hivens.ui.update

import dev.hivens.update.api.UpdatePhase
import dev.hivens.update.api.UpdateView
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
/** A launcher that updates at start waits on its loading screen only while a newer version is coming in. */
class StartupUpdateTest {

    private fun view(phase: UpdatePhase, target: String? = "2.5.1") = UpdateView(running = "2.5.0", phase = phase, target = target)

    @Test
    fun `a version coming in is waited for and shown, and the launcher starts again once it is made`() = runTest {
        val state = MutableStateFlow(view(UpdatePhase.Checking))
        val gate = StartupUpdate(firstAnswer = 5.seconds)
        val waiting = async { gate.await(state) }

        state.value = view(UpdatePhase.Fetching(10, 100))
        advanceUntilIdle()
        assertEquals(UpdatePhase.Fetching(10, 100), gate.coming.value?.phase, "the loading screen shows the download")

        state.value = view(UpdatePhase.Assembling)
        state.value = view(UpdatePhase.Ready)
        assertEquals(StartupUpdate.Outcome.Restart, waiting.await())
    }

    @Test
    fun `the person starting now ends the wait and the screen shows the update no more`() = runTest {
        val state = MutableStateFlow(view(UpdatePhase.Fetching(1, 100)))
        val gate = StartupUpdate()
        val waiting = async { gate.await(state) }
        advanceUntilIdle()

        gate.skip()

        assertEquals(StartupUpdate.Outcome.Start, waiting.await())
        assertNull(gate.coming.value)
    }

    @Test
    fun `nothing newer, no network or a failure on the way start the launcher as it is`() = runTest {
        assertEquals(StartupUpdate.Outcome.Start, StartupUpdate().await(MutableStateFlow(view(UpdatePhase.UpToDate, target = null))))
        assertEquals(StartupUpdate.Outcome.Start, StartupUpdate().await(MutableStateFlow(view(UpdatePhase.WaitingForNetwork))))
        assertEquals(StartupUpdate.Outcome.Start, StartupUpdate().await(MutableStateFlow(view(UpdatePhase.NotBuiltHere))))

        val state = MutableStateFlow(view(UpdatePhase.Fetching(1, 100)))
        val gate = StartupUpdate()
        val waiting = async { gate.await(state) }
        advanceUntilIdle()
        state.value = view(UpdatePhase.Failed("the line broke", retrying = true))
        assertEquals(StartupUpdate.Outcome.Start, waiting.await())
    }

    @Test
    fun `a version already made at start is not waited on, which would only start the same refusal again`() = runTest {
        assertEquals(StartupUpdate.Outcome.Start, StartupUpdate().await(MutableStateFlow(view(UpdatePhase.Ready))))
    }

    @Test
    fun `an update that does not answer in time does not hold the start`() = runTest {
        assertEquals(StartupUpdate.Outcome.Start, StartupUpdate(firstAnswer = 3.seconds).await(MutableStateFlow(view(UpdatePhase.Checking))))
    }
}
