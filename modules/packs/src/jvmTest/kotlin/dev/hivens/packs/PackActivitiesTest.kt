package dev.hivens.packs

import dev.hivens.activity.api.ActivityAction
import dev.hivens.activity.api.ActivityCall
import dev.hivens.activity.api.ActivityKind
import dev.hivens.activity.api.ActivityPhase
import dev.hivens.activity.api.ActivityReport
import dev.hivens.core.update.PackUpdateStatus
import dev.hivens.launch.InstanceWork
import dev.hivens.launch.api.LaunchView
import dev.hivens.launcher.InstallPhase
import dev.hivens.launcher.InstallSnapshot
import dev.hivens.launcher.PackOperation
import dev.hivens.launcher.PackOperationKind
import dev.hivens.launcher.PackOperationPhase
import dev.hivens.launcher.instance.InstanceContentUpdater
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackKeys
import dev.hivens.packs.api.PackLaunch
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.PackReference
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What the work on packs reads as on the list of what the launcher is doing. */
@OptIn(ExperimentalCoroutinesApi::class)
class PackActivitiesTest {

    private val installs = MutableStateFlow<Map<String, InstallSnapshot>>(emptyMap())
    private val operations = MutableStateFlow<Map<String, PackOperation>>(emptyMap())
    private val updates = MutableStateFlow<Map<String, PackUpdateStatus>>(emptyMap())
    private val content = MutableStateFlow<Map<String, InstanceContentUpdater.Run>>(emptyMap())
    private val launches = MutableStateFlow<Map<String, PackLaunch>>(emptyMap())
    private val launch = MutableStateFlow<LaunchView>(LaunchView.Idle)
    private val packs = MutableStateFlow(
        listOf(PackInstance("p", PackReference(PackOrigin("Mirror"), "industrial", "1"), "Industrial", "industrial", 0L, iconUrl = "https://x/i.png")),
    )

    private fun TestScope.told(): () -> List<ActivityReport> {
        val list = packActivities(PackWork(installs, operations, updates, content, launches, launch, packs), backgroundScope)
        return { runCurrent(); list.value }
    }

    private fun install(phase: InstallPhase) = mapOf("k" to InstallSnapshot("k", PackOrigin("Mirror"), "create", "2", "Create", null, phase))

    @Test
    fun `an install counts its files and can be cancelled until it ends`() = runTest {
        val told = told()
        installs.value = install(InstallPhase.Running(3, 97, "create.jar"))
        val running = told().single()
        assertEquals(ActivityPhase.Running(3, 97, "create.jar"), running.phase)
        assertEquals(mapOf(ActivityAction.Cancel to ActivityCall(PackKeys.CANCEL_INSTALL_ID, "k")), running.actions)

        installs.value = install(InstallPhase.Failed("neoforge cannot be installed here"))
        val failed = told().single()
        assertEquals(ActivityPhase.Failed("neoforge cannot be installed here"), failed.phase)
        assertTrue(failed.actions.isEmpty(), "an install that is over has nothing left to cancel")
        assertTrue(failed.lasting, "whoever shows the install lets go of it once shown")
    }

    @Test
    fun `an update and a repair somebody asked for are told under the pack's name and picture`() = runTest {
        val told = told()
        operations.value = mapOf("p" to PackOperation("p", PackOperationKind.Repair, PackOperationPhase.Running(2, 9, "a.jar")))
        val repair = told().single()
        assertEquals(ActivityKind.Repair, repair.kind)
        assertEquals("Industrial" to "https://x/i.png", repair.title to repair.iconUrl)

        operations.value = mapOf("p" to PackOperation("p", PackOperationKind.Repair, PackOperationPhase.Repaired(9, 1, listOf("b.jar"))))
        assertEquals(ActivityPhase.Failed("b.jar"), told().single().phase, "a repair that left a file missing did not succeed")

        operations.value = mapOf("p" to PackOperation("p", PackOperationKind.Reattach, PackOperationPhase.Updated("2")))
        assertEquals(ActivityKind.Update to ActivityPhase.Succeeded, told().single().let { it.kind to it.phase })
    }

    @Test
    fun `an operation that was refused did nothing and is not told`() = runTest {
        val told = told()
        operations.value = mapOf("p" to PackOperation("p", PackOperationKind.Update, PackOperationPhase.Refused(InstanceWork.Repair)))
        assertTrue(told().isEmpty())
    }

    @Test
    fun `a background update is told by its end, and a check takes the end back`() = runTest {
        val told = told()
        updates.value = mapOf("p" to PackUpdateStatus.Failed("offline"))
        val failed = told().single()
        assertEquals(ActivityPhase.Failed("offline"), failed.phase)
        assertFalse(failed.lasting)

        updates.value = mapOf("p" to PackUpdateStatus.UpToDate)
        assertTrue(told().isEmpty())
    }

    @Test
    fun `a batch of content updates that lost a file did not succeed`() = runTest {
        fun run(done: Int, failed: List<String>, finished: Boolean) = mapOf(
            "dir" to InstanceContentUpdater.Run(title = "Industrial", total = 4, done = done, current = "sodium.jar", failed = failed, finished = finished),
        )
        val told = told()
        content.value = run(1, emptyList(), finished = false)
        assertEquals(ActivityPhase.Running(1, 4, "sodium.jar"), told().single().phase)

        content.value = run(4, listOf("iris.jar"), finished = true)
        assertEquals(ActivityPhase.Failed("iris.jar"), told().single().phase)
    }

    @Test
    fun `a launch is told until the game is up, by its files, and stops by its pack`() = runTest {
        val told = told()
        launches.value = mapOf("p" to PackLaunch.Preparing)
        launch.value = LaunchView.Preparing("sync", 0.2f)
        assertEquals(ActivityPhase.Running(0, 0), told().single().phase, "a stage is the machine's word and not for a screen")

        launches.value = mapOf("p" to PackLaunch.Downloading(0.5f))
        launch.value = LaunchView.Downloading(file = 34, files = 97, downloadedBytes = 5, totalBytes = 10, bytesPerSecond = 1)
        val downloading = told().single()
        assertEquals(ActivityPhase.Running(34, 97), downloading.phase)
        assertEquals(ActivityCall(PackKeys.STOP_PACK_ID, "p"), downloading.actions[ActivityAction.Cancel])

        launches.value = mapOf("p" to PackLaunch.Running)
        assertTrue(told().isEmpty())
    }
}
