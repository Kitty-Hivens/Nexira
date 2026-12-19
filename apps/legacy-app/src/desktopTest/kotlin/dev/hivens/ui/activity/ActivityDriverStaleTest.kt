package dev.hivens.ui.activity

import dev.hivens.core.activity.ActivityAction
import dev.hivens.core.activity.ActivityPhase
import dev.hivens.core.activity.ActivityRegistry
import dev.hivens.core.api.interfaces.IPackRepository
import dev.hivens.packs.api.PackInstance
import dev.hivens.clock.Clock
import dev.hivens.core.update.PackUpdateStatus
import dev.hivens.core.update.PackUpdateStatusHub
import dev.hivens.launcher.InstallPhase
import dev.hivens.launcher.InstallSnapshot
import dev.hivens.launcher.instance.InstanceContentUpdater
import dev.hivens.launcher.sources.EngineSources
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Drives the DRIVER, which the first version of this file did not: it built a
 * registry, called `dismiss` on it by hand and asserted the entry left. That
 * proved the registry works and said nothing about the code under test -- removing
 * the driver's own `dismiss` would have left it green, which is exactly the defect
 * it was written for.
 *
 * Every source here keeps settled entries and re-emits its whole map on any
 * change, so the two things that matter are: an entry leaves when its work leaves
 * flight, and a re-emission carrying nothing new does not resurrect what the user
 * dismissed.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ActivityDriverStaleTest {

    private class FakeHub : PackUpdateStatusHub {
        val state = MutableStateFlow<Map<String, PackUpdateStatus>>(emptyMap())
        override val statuses: StateFlow<Map<String, PackUpdateStatus>> = state
        override fun report(id: String, status: PackUpdateStatus) {
            state.value = state.value + (id to status)
        }
    }

    private class FakeRepo : IPackRepository {
        override fun observe() = MutableStateFlow(emptyList<PackInstance>())
        override suspend fun list(): List<PackInstance> = emptyList()
        override suspend fun get(id: String): PackInstance? = null
        override suspend fun put(instance: PackInstance) = Unit
        override suspend fun delete(id: String) = Unit
    }

    private fun keys(reg: ActivityRegistry) = reg.activities.value.map { it.key }

    @Test
    fun `an update that settles takes its entry with it`() = runTest {
        val reg = ActivityRegistry(scope = this, clock = Clock { 0L }, terminalHoldMs = 60_000)
        val hub = FakeHub()
        driver(reg, hub).start()

        hub.report("x", PackUpdateStatus.Updated("6"))
        runCurrent()
        assertEquals(listOf("update:x"), keys(reg), "an applied update is worth narrating")

        // The hub keeps its key forever; the next pass simply finds nothing to do.
        hub.report("x", PackUpdateStatus.UpToDate)
        runCurrent()
        assertTrue(keys(reg).isEmpty(), "a settled check must take its entry off the surface")
    }

    @Test
    fun `a dismissed failure is not resurrected by an unrelated emission`() = runTest {
        val reg = ActivityRegistry(scope = this, clock = Clock { 0L }, terminalHoldMs = 60_000)
        val hub = FakeHub()
        driver(reg, hub).start()

        hub.report("bad", PackUpdateStatus.Failed("boom"))
        runCurrent()
        assertEquals(listOf("update:bad"), keys(reg))

        // The user takes it off the surface. The hub still holds the failure.
        reg.dismiss("update:bad")
        runCurrent()
        assertTrue(keys(reg).isEmpty())

        // Something else moves, so the whole map is re-emitted -- including "bad",
        // whose status has not changed. It must not come back.
        hub.report("other", PackUpdateStatus.Failed("unrelated"))
        runCurrent()
        assertEquals(listOf("update:other"), keys(reg), "only the new failure belongs on the surface")
    }

    @Test
    fun `a repeated identical status is not reported twice`() = runTest {
        val reg = ActivityRegistry(scope = this, clock = Clock { 0L }, terminalHoldMs = 4_000)
        val hub = FakeHub()
        driver(reg, hub).start()

        hub.report("x", PackUpdateStatus.Updated("6"))
        runCurrent()

        // Re-emitting the same status must not restart the entry's hold, or a
        // success sitting beside a busy job would never age out.
        repeat(5) {
            hub.report("noise$it", PackUpdateStatus.UpToDate)
            runCurrent()
        }
        advanceTimeBy(5_000)
        runCurrent()
        assertTrue(
            reg.activities.value.none { it.key == "update:x" },
            "the hold should have run out rather than being restarted by the noise",
        )
    }

    @Test
    fun `a content batch narrates its count and settles on the outcome`() = runTest {
        val reg = ActivityRegistry(scope = this, clock = Clock { 0L }, terminalHoldMs = 60_000)
        val runs = MutableStateFlow<Map<String, InstanceContentUpdater.Run>>(emptyMap())
        driver(reg, FakeHub(), runs).start()

        runs.value = mapOf("dir" to run(total = 4, done = 1, current = "sodium.jar"))
        runCurrent()
        assertEquals(
            ActivityPhase.Running(1, 4, "sodium.jar"),
            reg.activities.value.single { it.key == "content:dir" }.phase,
            "the files-of-files count is the whole progress model",
        )

        runs.value = mapOf("dir" to run(total = 4, done = 4, finished = true, failed = listOf("iris.jar")))
        runCurrent()
        assertEquals(
            ActivityPhase.Failed("iris.jar"),
            reg.activities.value.single { it.key == "content:dir" }.phase,
            "a batch that lost a file did not succeed",
        )
    }

    /**
     * The install service drops a key when the screen that started it dismisses it.
     * Remembered past that, an import retried into the same failure matched the
     * old phase and the surface said nothing the second time.
     */
    @Test
    fun `a retried install that fails the same way is said again`() = runTest {
        val reg = ActivityRegistry(scope = this, clock = Clock { 0L }, terminalHoldMs = 60_000)
        val installs = MutableStateFlow<Map<String, InstallSnapshot>>(emptyMap())
        driver(reg, FakeHub(), installs = installs).start()
        val failed = InstallSnapshot("import:a", EngineSources.Mirror, "a", "", "a.mrpack", null, InstallPhase.Failed("bad archive"))

        installs.value = mapOf(failed.key to failed)
        runCurrent()
        reg.dismiss("install:import:a")
        installs.value = emptyMap()
        runCurrent()

        installs.value = mapOf(failed.key to failed)
        runCurrent()
        assertEquals(listOf("install:import:a"), keys(reg), "the second failure went unsaid")
    }

    /**
     * The sequence a real install walks, which nothing covered: progress, then a
     * failure under the same key. What the report that opened this was about is the
     * far end of it -- a pill still offering Cancel three minutes after the job died
     * -- so the transition itself is pinned here: the phase ends terminal and the
     * control that acts on live work is gone with it.
     */
    @Test
    fun `an install that fails after progress ends as a failure with nothing to cancel`() = runTest {
        val reg = ActivityRegistry(scope = this, clock = Clock { 0L }, terminalHoldMs = 60_000)
        val installs = MutableStateFlow<Map<String, InstallSnapshot>>(emptyMap())
        driver(reg, FakeHub(), installs = installs).start()
        fun snapshot(phase: InstallPhase) =
            InstallSnapshot("Mirror:Create:0.1.51", EngineSources.Mirror, "Create", "0.1.51", "Create", null, phase)

        installs.value = mapOf("Mirror:Create:0.1.51" to snapshot(InstallPhase.Running(0, 0, "")))
        runCurrent()
        installs.value = mapOf("Mirror:Create:0.1.51" to snapshot(InstallPhase.Running(3, 97, "create.jar")))
        runCurrent()
        // One Running after another only advances a measure, which the registry
        // publishes on its own tick rather than at once. The shape changes below do
        // not wait, which is the half of that rule this is here to lean on.
        advanceTimeBy(300)
        runCurrent()
        val running = reg.activities.value.single()
        assertEquals(ActivityPhase.Running(3, 97, "create.jar"), running.phase)
        assertEquals(setOf(ActivityAction.Cancel), running.actions, "live work can be called off")

        installs.value = mapOf("Mirror:Create:0.1.51" to snapshot(InstallPhase.Failed("neoforge cannot be installed here")))
        runCurrent()
        val failed = reg.activities.value.single()
        assertEquals(ActivityPhase.Failed("neoforge cannot be installed here"), failed.phase)
        assertTrue(failed.actions.isEmpty(), "a job that is over offers nothing to act on but leaving")
    }

    /**
     * The sources are state flows, which hand over the latest map and not every one. A job that ended and was dismissed
     * before the driver looked again is seen as running and then as gone, with no end in between.
     */
    @Test
    fun `a job whose source lets go of it while it runs leaves the surface`() = runTest {
        val reg = ActivityRegistry(scope = this, clock = Clock { 0L }, terminalHoldMs = 60_000)
        val installs = MutableStateFlow<Map<String, InstallSnapshot>>(emptyMap())
        val runs = MutableStateFlow<Map<String, InstanceContentUpdater.Run>>(emptyMap())
        driver(reg, FakeHub(), runs, installs).start()

        installs.value = mapOf("a" to InstallSnapshot("a", EngineSources.Mirror, "a", "", "Create", null, InstallPhase.Running(3, 97, "create.jar")))
        runs.value = mapOf("dir" to run(total = 4, done = 1))
        runCurrent()
        assertEquals(setOf("install:a", "content:dir"), keys(reg).toSet())

        installs.value = mapOf("a" to installs.value.getValue("a").copy(phase = InstallPhase.Failed("boom")))
        installs.value = emptyMap()
        runs.value = emptyMap()
        runCurrent()
        assertEquals(emptyList(), keys(reg), "work that is over is still offered to be cancelled")
    }

    private fun run(
        total: Int,
        done: Int,
        current: String? = null,
        failed: List<String> = emptyList(),
        finished: Boolean = false,
    ) = InstanceContentUpdater.Run(
        title = "Pack",
        total = total,
        done = done,
        current = current,
        failed = failed,
        finished = finished,
    )

    private fun TestScope.driver(
        reg: ActivityRegistry,
        hub: FakeHub,
        content: StateFlow<Map<String, InstanceContentUpdater.Run>> = MutableStateFlow(emptyMap()),
        installs: StateFlow<Map<String, InstallSnapshot>> = MutableStateFlow(emptyMap()),
    ) = ActivityDriver(
        registry = reg,
        installs = installs,
        updates = hub.statuses,
        contentUpdates = content,
        repository = FakeRepo(),
        appScope = backgroundScope,
    )
}
