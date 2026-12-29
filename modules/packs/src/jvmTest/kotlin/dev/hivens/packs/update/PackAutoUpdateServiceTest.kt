package dev.hivens.packs.update

import dev.hivens.pack.apply.InstanceRemovedException
import dev.hivens.packs.api.InstanceWork
import dev.hivens.packs.api.PackBuild
import dev.hivens.packs.api.PackRepository
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.PackReference
import dev.hivens.launch.InstanceWorkRegistry
import dev.hivens.packs.api.CompatChange
import dev.hivens.packs.api.PackSnapshot
import dev.hivens.packs.api.PackUpdateSettings
import dev.hivens.packs.api.PackUpdateView
import dev.hivens.packs.api.RuntimeChangePolicy
import dev.hivens.packs.api.PackUpdater
import dev.hivens.packs.api.UpdateCheck
import dev.hivens.packs.api.UpdateDirection
import dev.hivens.packs.api.UpdateOutcome
import dev.hivens.packs.api.UpdatePlan
import dev.hivens.launcher.sources.EngineSources
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class PackAutoUpdateServiceTest {

    private class FakeRepo(initial: List<PackInstance>) : PackRepository {
        private val map = LinkedHashMap<String, PackInstance>().apply { initial.forEach { put(it.id, it) } }
        private val flow = MutableStateFlow(map.values.toList())
        override fun observe(): StateFlow<List<PackInstance>> = flow.asStateFlow()
        override suspend fun list() = map.values.toList()
        override suspend fun get(id: String) = map[id]
        override suspend fun put(instance: PackInstance) { map[instance.id] = instance; flow.value = map.values.toList() }
        override suspend fun delete(id: String) { map.remove(id); flow.value = map.values.toList() }
    }

    /** Returns a scripted check per instance id and records which ids were applied. */
    private class FakeUpdater(
        private val checks: Map<String, UpdateCheck>,
        /** Instance ids no source can offer other builds for. */
        private val unhandled: Set<String> = emptySet(),
    ) : PackUpdater {
        val applied = mutableListOf<String>()
        override fun handles(instance: PackInstance): Boolean = instance.id !in unhandled
        override suspend fun checkForUpdate(instance: PackInstance, forceRefresh: Boolean): UpdateCheck =
            checks[instance.id] ?: UpdateCheck.UpToDate
        override suspend fun previewSwitch(instance: PackInstance, targetVersion: String): UpdateCheck =
            checks[instance.id] ?: UpdateCheck.UpToDate
        override suspend fun applyUpdate(
            instance: PackInstance,
            targetVersion: String?,
            progress: ((Int, Int, String) -> Unit)?,
        ): UpdateOutcome {
            applied += instance.id
            return UpdateOutcome.Applied("2026.02.02", CompatChange.Same, UpdatePlan())
        }
        override suspend fun availableBuilds(instance: PackInstance): List<PackBuild> = emptyList()
        override fun availableBuildsStream(instance: PackInstance): Flow<List<PackBuild>> = flowOf(emptyList())
        override fun listSnapshots(instance: PackInstance): List<PackSnapshot> = emptyList()
        override suspend fun rollback(instance: PackInstance, snapshotId: String): PackInstance = instance
    }

    private fun instance(id: String, origin: PackOrigin = EngineSources.Mirror, followLatest: Boolean = true) =
        PackInstance(
            id = id,
            packRef = PackReference(origin, id, "2026.01.01"),
            displayName = id,
            instanceDirName = id,
            createdAtEpoch = 0L,
            pinnedPackVersion = "2026.01.01",
            followLatest = followLatest,
        )

    private fun settings(auto: Boolean = true, amber: RuntimeChangePolicy = RuntimeChangePolicy.Ask) =
        PackUpdateSettings(auto = auto, runtimeChange = amber)

    private fun available(compat: CompatChange, direction: UpdateDirection = UpdateDirection.Newer) =
        UpdateCheck.Available("2026.01.01", "2026.02.02", direction, compat, UpdatePlan(toUpdate = listOf("mods/x.jar")))

    @Test
    fun `green auto-applies while amber under Ask is held`() = runTest {
        val repo = FakeRepo(listOf(instance("green"), instance("amber")))
        val updater = FakeUpdater(
            mapOf("green" to available(CompatChange.Same), "amber" to available(CompatChange.McBump)),
        )
        val service = PackAutoUpdateService(repo, updater, { settings(amber = RuntimeChangePolicy.Ask) }, InstanceWorkRegistry(), { null })

        service.runOnce()

        assertEquals(listOf("green"), updater.applied)
        assertTrue(service.statuses.value["green"] is PackUpdateView.Updated)
        assertTrue(service.statuses.value["amber"] is PackUpdateView.Pending)
    }

    // Ask and Hold both leave the build pending; only the flag on the status tells
    // the ambient surfaces which one asked for attention.
    @Test
    fun `pending under Ask asks, pending under Hold does not`() = runTest {
        suspend fun pendingUnder(amber: RuntimeChangePolicy): PackUpdateView.Pending {
            val repo = FakeRepo(listOf(instance("amber")))
            val updater = FakeUpdater(mapOf("amber" to available(CompatChange.McBump)))
            val service = PackAutoUpdateService(repo, updater, { settings(amber = amber) }, InstanceWorkRegistry(), { null })
            service.runOnce()
            assertTrue(updater.applied.isEmpty(), "$amber must not apply an amber change")
            return service.statuses.value["amber"] as PackUpdateView.Pending
        }

        assertEquals(false, pendingUnder(RuntimeChangePolicy.Ask).held)
        assertEquals(true, pendingUnder(RuntimeChangePolicy.Hold).held)
    }

    /**
     * The pass used to ask nothing about what else was happening to a pack, so it
     * rewrote the files of a game that was reading them, or raced an update the
     * player had started from the pack's page.
     */
    @Test
    fun `a pack in use or already being worked on is left for the next pass`() = runTest {
        val repo = FakeRepo(listOf(instance("playing"), instance("busy"), instance("free")))
        val updater = FakeUpdater(
            mapOf(
                "playing" to available(CompatChange.Same),
                "busy" to available(CompatChange.Same),
                "free" to available(CompatChange.Same),
            ),
        )
        val work = InstanceWorkRegistry()
        val release = CompletableDeferred<Unit>()
        val holder = launch { work.during("busy", InstanceWork.Repair) { release.await() } }
        runCurrent()

        PackAutoUpdateService(repo, updater, { settings() }, work, { "playing" }).runOnce()

        assertEquals(listOf("free"), updater.applied)
        release.complete(Unit)
        holder.join()
    }

    @Test
    fun `an applying update marks its pack as busy while it runs`() = runTest {
        val repo = FakeRepo(listOf(instance("green")))
        val work = InstanceWorkRegistry()
        var seen: InstanceWork? = null
        val updater = object : PackUpdater by FakeUpdater(mapOf("green" to available(CompatChange.Same))) {
            override suspend fun applyUpdate(
                instance: PackInstance,
                targetVersion: String?,
                progress: ((Int, Int, String) -> Unit)?,
            ): UpdateOutcome {
                seen = work.workOn(instance.id)
                return UpdateOutcome.Applied("2026.02.02", CompatChange.Same, UpdatePlan())
            }
        }

        PackAutoUpdateService(repo, updater, { settings() }, work, { null }).runOnce()

        assertEquals(InstanceWork.Update, seen, "the launch controls read this to say why Play waits")
        assertEquals(null, work.workOn("green"))
    }

    /**
     * The check is a network round trip, and what the pass saw before it is old by
     * the time it returns. An install claimed in that gap, or a Play accepted, used
     * to find the update running beside it anyway.
     */
    @Test
    fun `work or a launch that starts while the check is out leaves the update for the next pass`() = runTest {
        val repo = FakeRepo(listOf(instance("installing"), instance("launched")))
        val work = InstanceWorkRegistry()
        var running: String? = null
        val fake = FakeUpdater(mapOf("installing" to available(CompatChange.Same), "launched" to available(CompatChange.Same)))
        val updater = object : PackUpdater by fake {
            override suspend fun checkForUpdate(instance: PackInstance, forceRefresh: Boolean): UpdateCheck {
                when (instance.id) {
                    "installing" -> work.claim(instance.id, InstanceWork.ContentInstall)
                    "launched" -> running = instance.id
                }
                return fake.checkForUpdate(instance, forceRefresh)
            }
        }
        val service = PackAutoUpdateService(repo, updater, { settings() }, work, { running })

        service.runOnce()

        assertTrue(fake.applied.isEmpty(), "applied ${fake.applied}")
        assertTrue(service.statuses.value["installing"] is PackUpdateView.Pending)
        assertTrue(service.statuses.value["launched"] is PackUpdateView.Pending)
        assertEquals(null, work.workOn("launched"), "the mark taken for the launched pack is let go")
    }

    /**
     * The pass read the record before its check went out. A detach that landed while
     * it was out had the build applied over the player's own pack, bound to its
     * server again.
     */
    @Test
    fun `a pack detached while the check is out is left alone`() = runTest {
        val repo = FakeRepo(listOf(instance("detached")))
        val fake = FakeUpdater(mapOf("detached" to available(CompatChange.Same)))
        val updater = object : PackUpdater by fake {
            override suspend fun checkForUpdate(instance: PackInstance, forceRefresh: Boolean): UpdateCheck {
                repo.put(instance.copy(packRef = instance.packRef.copy(origin = PackOrigin.Local), forkedFrom = instance.packRef))
                return fake.checkForUpdate(instance, forceRefresh)
            }
        }
        val service = PackAutoUpdateService(repo, updater, { settings() }, InstanceWorkRegistry(), { null })

        service.runOnce()

        assertTrue(fake.applied.isEmpty(), "applied ${fake.applied}")
        assertEquals(null, service.statuses.value["detached"], "nothing failed and nothing is pending for it")
    }

    /** Deleted between the check and the apply: nothing failed, and there is no card left to badge. */
    @Test
    fun `a pack deleted during the pass is not reported as failed`() = runTest {
        val repo = FakeRepo(listOf(instance("gone")))
        val updater = object : PackUpdater by FakeUpdater(mapOf("gone" to available(CompatChange.Same))) {
            override suspend fun applyUpdate(
                instance: PackInstance,
                targetVersion: String?,
                progress: ((Int, Int, String) -> Unit)?,
            ): UpdateOutcome = throw InstanceRemovedException(instance)
        }
        val service = PackAutoUpdateService(repo, updater, { settings() }, InstanceWorkRegistry(), { null })

        service.runOnce()

        assertEquals(null, service.statuses.value["gone"])
    }

    @Test
    fun `amber applies under snapshot-then-apply`() = runTest {
        val repo = FakeRepo(listOf(instance("amber")))
        val updater = FakeUpdater(mapOf("amber" to available(CompatChange.LoaderSwap)))
        val service = PackAutoUpdateService(repo, updater, { settings(amber = RuntimeChangePolicy.SnapshotThenApply) }, InstanceWorkRegistry(), { null })

        service.runOnce()

        assertEquals(listOf("amber"), updater.applied)
        assertTrue(service.statuses.value["amber"] is PackUpdateView.Updated)
    }

    @Test
    fun `a pinned instance is skipped whatever its source offers`() = runTest {
        val repo = FakeRepo(listOf(instance("pinned", followLatest = false)))
        val updater = FakeUpdater(mapOf("pinned" to available(CompatChange.Same)))
        val service = PackAutoUpdateService(repo, updater, { settings() }, InstanceWorkRegistry(), { null })

        service.runOnce()

        assertTrue(updater.applied.isEmpty())
        assertTrue(service.statuses.value.isEmpty())
    }

    @Test
    fun `an instance nothing can offer builds for is skipped`() = runTest {
        // A locally created pack, or one synced from a game server: there is no
        // version feed to ask. The pass asks the updater whether it handles the
        // instance rather than testing where the pack came from, so a source that
        // learns to update is not silently left out of this loop.
        val repo = FakeRepo(listOf(instance("local", origin = PackOrigin.Local)))
        val updater = FakeUpdater(mapOf("local" to available(CompatChange.Same)), unhandled = setOf("local"))
        val service = PackAutoUpdateService(repo, updater, { settings() }, InstanceWorkRegistry(), { null })

        service.runOnce()

        assertTrue(updater.applied.isEmpty())
        assertTrue(service.statuses.value.isEmpty())
    }

    @Test
    fun `an instance from another source is updated once something handles it`() = runTest {
        // The behaviour this replaced: the pass tested for the mirror by name, so
        // a Modrinth instance was never even checked no matter what could update it.
        val repo = FakeRepo(listOf(instance("mr", origin = EngineSources.Modrinth)))
        val updater = FakeUpdater(mapOf("mr" to available(CompatChange.Same)))
        val service = PackAutoUpdateService(repo, updater, { settings() }, InstanceWorkRegistry(), { null })

        service.runOnce()

        assertEquals(listOf("mr"), updater.applied)
    }

    @Test
    fun `disabled setting is a no-op`() = runTest {
        val repo = FakeRepo(listOf(instance("green")))
        val updater = FakeUpdater(mapOf("green" to available(CompatChange.Same)))
        val service = PackAutoUpdateService(repo, updater, { settings(auto = false) }, InstanceWorkRegistry(), { null })

        service.runOnce()

        assertTrue(updater.applied.isEmpty())
    }

    /** A rollback pins the pack, and one made while the pass was on its way had the build it undid applied again. */
    @Test
    fun `a pack pinned while the check is out is left alone`() = runTest {
        val repo = FakeRepo(listOf(instance("pinned")))
        val fake = FakeUpdater(mapOf("pinned" to available(CompatChange.Same)))
        val updater = object : PackUpdater by fake {
            override suspend fun checkForUpdate(instance: PackInstance, forceRefresh: Boolean): UpdateCheck {
                repo.put(instance.copy(followLatest = false))
                return fake.checkForUpdate(instance, forceRefresh)
            }
        }
        val service = PackAutoUpdateService(repo, updater, { settings() }, InstanceWorkRegistry(), { null })

        service.runOnce()

        assertTrue(fake.applied.isEmpty(), "applied ${fake.applied}")
        assertEquals(null, service.statuses.value["pinned"])
    }
}
