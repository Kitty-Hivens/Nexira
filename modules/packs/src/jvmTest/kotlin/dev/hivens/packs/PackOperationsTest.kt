package dev.hivens.packs

import dev.hivens.launcher.smrt.SmrtSyncService
import dev.hivens.packs.api.OperationStatus
import dev.hivens.packs.api.PackOperationKind
import dev.hivens.packs.api.PackOperationView
import dev.hivens.packs.api.PackRepository
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.PackReference
import dev.hivens.launch.InstanceWorkRegistry
import dev.hivens.packs.api.CompatChange
import dev.hivens.packs.api.PackBuild
import dev.hivens.packs.api.PackSnapshot
import dev.hivens.packs.update.PackUpdateStatusHub
import dev.hivens.packs.api.PackUpdateView
import dev.hivens.packs.api.PackUpdater
import dev.hivens.packs.api.UpdateCheck
import dev.hivens.packs.api.UpdateOutcome
import dev.hivens.packs.instance.InstanceSizeService
import dev.hivens.packs.instance.PackInstanceService
import dev.hivens.launch.LauncherController
import dev.hivens.launch.RunningPackSource
import dev.hivens.packs.sources.RoutingPackUpdater
import dev.hivens.packs.api.SourceOperation
import dev.hivens.packs.api.SourcePackWork
import dev.hivens.packs.sources.SourceWorks
import dev.hivens.pack.apply.ApplyJournal
import dev.hivens.packs.api.PackReattacher
import dev.hivens.pack.apply.PackSnapshotService
import dev.hivens.packs.api.ReattachConfirmation
import dev.hivens.packs.api.ReattachPreview
import dev.hivens.packs.api.ReattachPreviewStaleException
import dev.hivens.packs.api.PackLaunch
import dev.hivens.test.stopThenDelete
import dev.hivens.widget.api.PickedCopies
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

    private class Packs(list: List<PackInstance>) : PackRepository {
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

    private fun ended(id: String): PackOperationView = runBlocking {
        withTimeout(5.seconds) { operations.operations.first { it[id]?.isRunning == false } }.getValue(id)
    }

    @Test
    fun `a reattach whose preview no longer holds ends as stale, not as a failure`() {
        assertEquals(true, operations.startReattach(detached, instances(Source(stale = true)), confirmed, mockk(relaxed = true)))
        assertEquals(PackOperationView(PackOperationKind.Reattach, OperationStatus.PreviewStale), ended(detached.id))
    }

    @Test
    fun `a reattach that lands ends on the build it put the pack on`() {
        assertEquals(true, operations.startReattach(detached, instances(Source(stale = false)), confirmed, mockk(relaxed = true)))
        assertEquals(OperationStatus.Done("5"), ended(detached.id).status)
    }

    /** An update the command starts says where it landed, and clears the waiting badge from inside the operation. */
    @Test
    fun `an update to the latest ends on the build it applied and clears the waiting badge`() {
        val pack = detached.copy(packRef = source, forkedFrom = null, pinnedPackVersion = "5")
        val hub = object : PackUpdateStatusHub {
            override val statuses = MutableStateFlow<Map<String, PackUpdateView>>(emptyMap())
            override fun report(id: String, status: PackUpdateView) {
                statuses.value = statuses.value + (id to status)
            }
            override fun forget(id: String) {
                statuses.value = statuses.value - id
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

        assertEquals(true, operations.startUpdate(pack, updater, hub))
        assertEquals(PackOperationView(PackOperationKind.Update, OperationStatus.Done("6")), ended(pack.id))
        assertEquals(mapOf(pack.id to PackUpdateView.UpToDate), hub.statuses.value)
    }

    /** With no module bringing the pack's source, the reattach ends saying which source is missing, and no other is asked. */
    @Test
    fun `a reattach to a source that is not loaded ends saying the source is missing`() {
        val instances = instances(Source(stale = false), loaded = false)
        assertEquals(PackOrigin("Shelf"), instances.reattachSourceMissing(detached))
        assertEquals(true, operations.startReattach(detached, instances, confirmed, mockk(relaxed = true)))
        assertEquals(OperationStatus.SourceRefused("Shelf"), ended(detached.id).status)
    }

    /** The same for an update: the operation ends on the refusal, which names the source. */
    @Test
    fun `an update of a pack whose source is not loaded ends saying the source is missing`() {
        val pack = detached.copy(packRef = source, forkedFrom = null, pinnedPackVersion = "5")
        val hub = object : PackUpdateStatusHub {
            override val statuses = MutableStateFlow<Map<String, PackUpdateView>>(emptyMap())
            override fun report(id: String, status: PackUpdateView) {
                statuses.value = statuses.value + (id to status)
            }
            override fun forget(id: String) {
                statuses.value = statuses.value - id
            }
        }

        assertEquals(true, operations.startUpdate(pack, RoutingPackUpdater(SourceWorks()), hub))
        assertEquals(OperationStatus.SourceRefused("Shelf"), ended(pack.id).status)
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
            override val statuses = MutableStateFlow<Map<String, PackUpdateView>>(emptyMap())
            override fun report(id: String, status: PackUpdateView) {
                statuses.value = statuses.value + (id to status)
            }
            override fun forget(id: String) {
                statuses.value = statuses.value - id
            }
        }
        val listingOnly = RoutingPackUpdater(SourceWorks.of(PackOrigin("Shelf") to SourceWorks.ListingOnly))

        assertEquals(true, operations.startUpdate(pack, listingOnly, hub))
        assertEquals(OperationStatus.SourceRefused("Shelf", SourceOperation.Update), ended(pack.id).status)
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
                override fun launched(pack: PackInstance, iconUrl: String?) = Unit
                override fun openBuilds(packId: String) = Unit
                override fun packMissing(packId: String) = Unit
                override fun packFound(packId: String) = Unit
            },
            installService = PackInstallService({ _, _, _ -> error("not installed here") }, scope),
            operations = operations,
            updater = RoutingPackUpdater(SourceWorks()),
            hub = object : PackUpdateStatusHub {
                override val statuses = MutableStateFlow<Map<String, PackUpdateView>>(emptyMap())
                override fun report(id: String, status: PackUpdateView) = Unit
                override fun forget(id: String) {
                    statuses.value = statuses.value - id
                }
            },
            instances = instances,
            packs = mockk(),
            sources = SourceWorks(),
            creator = mockk(),
            imports = mockk(),
            iconOf = { null },
            copies = PickedCopies.scratch(Path.of("/nonexistent")),
        )

        actions.reattach(detached, confirmed)
        assertEquals(OperationStatus.SourceRefused("Shelf"), ended(detached.id).status)
    }
}

/** The sources [reattachers] stand for, each able to take a detached pack back and nothing else. */
private fun sourcesOf(reattachers: Map<PackOrigin, PackReattacher>): SourceWorks =
    SourceWorks.of(*reattachers.map { (origin, taking) -> origin to object : SourcePackWork { override val reattacher: PackReattacher = taking } }.toTypedArray())
