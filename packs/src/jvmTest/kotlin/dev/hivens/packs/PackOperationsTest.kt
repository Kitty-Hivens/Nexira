package dev.hivens.packs

import dev.hivens.core.api.interfaces.IPackRepository
import dev.hivens.core.data.PackInstance
import dev.hivens.core.data.PackOrigin
import dev.hivens.core.data.PackReference
import dev.hivens.core.launch.InstanceWorkRegistry
import dev.hivens.core.update.CompatChange
import dev.hivens.core.update.PackBuild
import dev.hivens.core.update.PackSnapshot
import dev.hivens.core.update.PackUpdateStatus
import dev.hivens.core.update.PackUpdateStatusHub
import dev.hivens.core.update.PackUpdater
import dev.hivens.core.update.UpdateCheck
import dev.hivens.core.update.UpdateOutcome
import dev.hivens.launcher.PackInstallService
import dev.hivens.launcher.PackOperation
import dev.hivens.launcher.PackOperationKind
import dev.hivens.launcher.PackOperationPhase
import dev.hivens.launcher.PackOperationService
import dev.hivens.launcher.instance.InstanceSizeService
import dev.hivens.launcher.instance.PackInstanceService
import dev.hivens.launcher.launch.LauncherController
import dev.hivens.launcher.launch.RunningPackSource
import dev.hivens.launcher.sources.RoutingPackUpdater
import dev.hivens.launcher.sources.SourceOperation
import dev.hivens.launcher.sources.SourcePackWork
import dev.hivens.launcher.sources.SourceWorks
import dev.hivens.launcher.update.ApplyJournal
import dev.hivens.launcher.update.PackReattacher
import dev.hivens.launcher.update.PackSnapshotService
import dev.hivens.launcher.update.ReattachConfirmation
import dev.hivens.launcher.update.ReattachPreview
import dev.hivens.launcher.update.ReattachPreviewStaleException
import dev.hivens.packs.api.PackLaunch
import dev.hivens.test.stopThenDelete
import io.mockk.mockk
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json

/**
 * The operations the pack commands start, past the seam the command tests stop at:
 * what a reattach and an update leave on the operation the pack's surfaces read.
 */
class PackOperationsTest {

    private val dir: Path = Files.createTempDirectory("pack-operations-test")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @AfterTest
    fun tearDown() = stopThenDelete(scope, dir)

    private val source = PackReference(PackOrigin("Shelf"), "industrial", "5")

    /** A pack its player detached from [source]. */
    private val detached = PackInstance(
        id = "p1",
        packRef = source.copy(origin = PackOrigin.Local),
        displayName = "Industrial",
        instanceDirName = "industrial",
        createdAtEpoch = 1L,
        forkedFrom = source,
    )

    private val confirmed = ReattachConfirmation("5", "fingerprint")

    private class Packs(list: List<PackInstance>) : IPackRepository {
        private val all = MutableStateFlow(list)
        override fun observe(): StateFlow<List<PackInstance>> = all
        override suspend fun list(): List<PackInstance> = all.value
        override suspend fun get(id: String): PackInstance? = all.value.firstOrNull { it.id == id }
        override suspend fun put(instance: PackInstance) {
            all.value = all.value.filterNot { it.id == instance.id } + instance
        }
        override suspend fun delete(id: String) {
            all.value = all.value.filterNot { it.id == id }
        }
    }

    /** A source that takes the pack back, or refuses the preview as no longer holding when [stale]. */
    private class Source(private val stale: Boolean) : PackReattacher {
        override suspend fun previewReattach(instance: PackInstance, source: PackReference): ReattachPreview =
            error("not asked here")

        override suspend fun reattach(
            instance: PackInstance,
            source: PackReference,
            confirmed: ReattachConfirmation,
            progress: ((current: Int, total: Int, path: String) -> Unit)?,
        ): PackInstance {
            if (stale) throw ReattachPreviewStaleException(instance.id)
            progress?.invoke(1, 1, "mods/a.jar")
            return instance.copy(packRef = source.copy(version = "5"), forkedFrom = null, pinnedPackVersion = "5")
        }

        override suspend fun sourceName(source: PackReference): String? = null
    }

    private val operations = PackOperationService(scope, InstanceSizeService(dir, scope), InstanceWorkRegistry())

    private fun instances(reattacher: PackReattacher, loaded: Boolean = true) = PackInstanceService(
        repository = Packs(listOf(detached)),
        dataDir = dir,
        running = object : RunningPackSource {
            override val runningPackInstanceId: StateFlow<String?> = MutableStateFlow(null)
        },
        work = InstanceWorkRegistry(),
        snapshots = PackSnapshotService(dir, Json),
        journal = ApplyJournal(dir, Json),
        sizes = InstanceSizeService(dir, scope),
        sources = if (loaded) sourcesOf(mapOf(PackOrigin("Shelf") to reattacher)) else SourceWorks(),
    )

    private fun ended(id: String): PackOperation = runBlocking {
        withTimeout(5.seconds) { operations.operations.first { it[id]?.isRunning == false } }.getValue(id)
    }

    @Test
    fun `a reattach whose preview no longer holds ends as stale, not as a failure`() {
        assertEquals(true, operations.startReattach(detached, instances(Source(stale = true)), confirmed))
        assertEquals(PackOperation(detached.id, PackOperationKind.Reattach, PackOperationPhase.PreviewStale), ended(detached.id))
    }

    @Test
    fun `a reattach that lands ends on the build it put the pack on`() {
        assertEquals(true, operations.startReattach(detached, instances(Source(stale = false)), confirmed))
        assertEquals(PackOperationPhase.Updated("5"), ended(detached.id).phase)
    }

    /** An update the command starts says where it landed, and clears the waiting badge from inside the operation. */
    @Test
    fun `an update to the latest ends on the build it applied and clears the waiting badge`() {
        val pack = detached.copy(packRef = source, forkedFrom = null, pinnedPackVersion = "5")
        val hub = object : PackUpdateStatusHub {
            override val statuses = MutableStateFlow<Map<String, PackUpdateStatus>>(emptyMap())
            override fun report(id: String, status: PackUpdateStatus) {
                statuses.value = statuses.value + (id to status)
            }
        }
        val updater = object : PackUpdater {
            override suspend fun checkForUpdate(instance: PackInstance, forceRefresh: Boolean): UpdateCheck = UpdateCheck.UpToDate
            override suspend fun previewSwitch(instance: PackInstance, targetVersion: String): UpdateCheck = UpdateCheck.UpToDate
            override suspend fun applyUpdate(
                instance: PackInstance,
                targetVersion: String?,
                progress: ((current: Int, total: Int, path: String) -> Unit)?,
            ): UpdateOutcome = UpdateOutcome.Applied("6", CompatChange.Same, plan = null)
            override suspend fun availableBuilds(instance: PackInstance): List<PackBuild> = emptyList()
            override fun availableBuildsStream(instance: PackInstance): Flow<List<PackBuild>> = emptyFlow()
            override fun listSnapshots(instance: PackInstance): List<PackSnapshot> = emptyList()
            override suspend fun rollback(instance: PackInstance, snapshotId: String): PackInstance = instance
        }

        assertEquals(true, operations.startLatestUpdate(pack, updater, hub))
        assertEquals(PackOperation(pack.id, PackOperationKind.Update, PackOperationPhase.Updated("6")), ended(pack.id))
        assertEquals(mapOf(pack.id to PackUpdateStatus.UpToDate), hub.statuses.value)
    }

    /** With no module bringing the pack's source, the reattach ends saying which source is missing, and no other is asked. */
    @Test
    fun `a reattach to a source that is not loaded ends saying the source is missing`() {
        val instances = instances(Source(stale = false), loaded = false)
        assertEquals(PackOrigin("Shelf"), instances.reattachSourceMissing(detached))
        assertEquals(true, operations.startReattach(detached, instances, confirmed))
        assertEquals(PackOperationPhase.SourceRefused("Shelf"), ended(detached.id).phase)
    }

    /** The same for an update: the operation ends on the refusal, which names the source. */
    @Test
    fun `an update of a pack whose source is not loaded ends saying the source is missing`() {
        val pack = detached.copy(packRef = source, forkedFrom = null, pinnedPackVersion = "5")
        val hub = object : PackUpdateStatusHub {
            override val statuses = MutableStateFlow<Map<String, PackUpdateStatus>>(emptyMap())
            override fun report(id: String, status: PackUpdateStatus) {
                statuses.value = statuses.value + (id to status)
            }
        }

        assertEquals(true, operations.startLatestUpdate(pack, RoutingPackUpdater(SourceWorks()), hub))
        assertEquals(PackOperationPhase.SourceRefused("Shelf"), ended(pack.id).phase)
        assertEquals(emptyMap(), hub.statuses.value, "nothing says the pack is up to date")
    }

    /**
     * A source that is loaded and only lists cannot update its packs: the update ends on
     * that refusal, and is never reported as having landed on the build the pack is on.
     */
    @Test
    fun `an update of a pack whose source cannot update ends on that refusal, not as up to date`() {
        val pack = detached.copy(packRef = source, forkedFrom = null, pinnedPackVersion = "5")
        val hub = object : PackUpdateStatusHub {
            override val statuses = MutableStateFlow<Map<String, PackUpdateStatus>>(emptyMap())
            override fun report(id: String, status: PackUpdateStatus) {
                statuses.value = statuses.value + (id to status)
            }
        }
        val listingOnly = RoutingPackUpdater(SourceWorks.of(PackOrigin("Shelf") to SourceWorks.ListingOnly))

        assertEquals(true, operations.startLatestUpdate(pack, listingOnly, hub))
        assertEquals(PackOperationPhase.SourceRefused("Shelf", SourceOperation.Update), ended(pack.id).phase)
        assertEquals(emptyMap(), hub.statuses.value, "nothing says the pack is up to date")
    }

    /** Through the packs module's own entry, a reattach to a missing source is started and ends on the refusal, never dropped unsaid. */
    @Test
    fun `the packs reattach of a pack whose source is not loaded ends saying so`() {
        val instances = instances(Source(stale = false), loaded = false)
        val actions = LauncherPackActions(
            controller = mockk<LauncherController>(relaxed = true),
            host = object : PacksHost {
                override val launches: StateFlow<Map<String, PackLaunch>> = MutableStateFlow(emptyMap())
                override fun launched(pack: PackInstance) = Unit
                override fun packMissing(packId: String) = Unit
                override fun packFound(packId: String) = Unit
            },
            installService = PackInstallService({ _, _, _, _ -> error("not installed here") }, scope),
            operations = operations,
            updater = RoutingPackUpdater(SourceWorks()),
            hub = object : PackUpdateStatusHub {
                override val statuses = MutableStateFlow<Map<String, PackUpdateStatus>>(emptyMap())
                override fun report(id: String, status: PackUpdateStatus) = Unit
            },
            instances = instances,
        )

        actions.reattach(detached, confirmed)
        assertEquals(PackOperationPhase.SourceRefused("Shelf"), ended(detached.id).phase)
    }
}

/** The sources [reattachers] stand for, each able to take a detached pack back and nothing else. */
private fun sourcesOf(reattachers: Map<PackOrigin, PackReattacher>): SourceWorks =
    SourceWorks.of(*reattachers.map { (origin, taking) -> origin to object : SourcePackWork { override val reattacher: PackReattacher = taking } }.toTypedArray())
