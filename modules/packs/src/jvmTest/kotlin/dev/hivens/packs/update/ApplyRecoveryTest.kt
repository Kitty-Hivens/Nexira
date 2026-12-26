package dev.hivens.packs.update

import dev.hivens.launcher.smrt.SmrtSyncService
import dev.hivens.pack.apply.ApplyJournal
import dev.hivens.pack.apply.PendingApply
import dev.hivens.pack.apply.PackSnapshotService
import dev.hivens.packs.api.PackRepository
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackReference
import dev.hivens.files.DirectoryLock
import dev.hivens.launch.InstanceWorkRegistry
import dev.hivens.launcher.update.reattachArchiveDir
import dev.hivens.launcher.sources.EngineSources
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ApplyRecoveryTest {
    private val json = Json { ignoreUnknownKeys = true }

    private class FakeRepo : PackRepository {
        val map = LinkedHashMap<String, PackInstance>()
        private val flow = MutableStateFlow<List<PackInstance>>(emptyList())
        override fun observe(): StateFlow<List<PackInstance>> = flow
        override suspend fun list(): List<PackInstance> = map.values.toList()
        override suspend fun get(id: String): PackInstance? = map[id]
        override suspend fun put(instance: PackInstance) { map[instance.id] = instance; flow.value = map.values.toList() }
        override suspend fun delete(id: String) { map.remove(id) }
    }

    /** A repository whose write is interrupted, as a shutdown mid-rollback interrupts it. */
    private class CancellingRepo(private val held: PackInstance) : PackRepository {
        private val flow = MutableStateFlow<List<PackInstance>>(emptyList())
        override fun observe(): StateFlow<List<PackInstance>> = flow
        override suspend fun list(): List<PackInstance> = listOf(held)
        override suspend fun get(id: String): PackInstance? = held.takeIf { it.id == id }
        override suspend fun put(instance: PackInstance): Unit = throw CancellationException("shutting down")
        override suspend fun delete(id: String) = Unit
    }

    private fun instance(id: String, dir: String, followLatest: Boolean = true) = PackInstance(
        id = id,
        packRef = PackReference(EngineSources.Mirror, "pack", "5"),
        displayName = dir,
        instanceDirName = dir,
        createdAtEpoch = 0L,
        pinnedPackVersion = "5",
        followLatest = followLatest,
    )

    @Test
    fun `journal round-trips begin, list, complete`() {
        val dataDir = Files.createTempDirectory("aj")
        val journal = ApplyJournal(dataDir, json)
        assertTrue(journal.listPending().isEmpty())
        val entry = PendingApply("1", "inst", "snap-1", "5", "6", listOf("mods/a.jar"), 100L)
        journal.begin(entry)
        assertEquals(listOf(entry), journal.listPending())
        journal.complete("inst")
        assertTrue(journal.listPending().isEmpty())
    }

    @Test
    fun `recoverInterrupted rolls a half-applied instance back to its snapshot`() = runTest {
        val dataDir = Files.createTempDirectory("rec")
        val dir = "industrial"
        val clientDir = dataDir.resolve("instances").resolve(dir)
        val modsDir = clientDir.resolve("mods")
        Files.createDirectories(modsDir)
        Files.writeString(modsDir.resolve("a.jar"), "old-a")

        val snapshots = PackSnapshotService(dataDir, json)
        val journal = ApplyJournal(dataDir, json)
        val repo = FakeRepo()
        val preUpdate = instance("1", dir, followLatest = true)
        val managed = setOf("mods/a.jar", "mods/b.jar")
        val snap = snapshots.capture(clientDir, preUpdate, managed, "snap-1", 100L)

        // Simulate a partial apply then a crash: managed file replaced (new inode,
        // like the real ATOMIC_MOVE), a new managed file added, marker left, no commit.
        Files.delete(modsDir.resolve("a.jar"))
        Files.writeString(modsDir.resolve("a.jar"), "new-a")
        Files.writeString(modsDir.resolve("b.jar"), "new-b")
        journal.begin(PendingApply("1", dir, snap.id, "5", "6", managed.toList(), 100L))
        // What the registry says by the time the launcher starts again: the build the
        // crash interrupted, and a session played after the snapshot was taken.
        repo.put(preUpdate.copy(pinnedPackVersion = "6", playtimeSeconds = 900, notes = "after"))

        val recovered = ApplyRecovery(snapshots, repo, journal, dataDir, InstanceWorkRegistry()).recoverInterrupted()

        assertEquals(listOf(dir), recovered)
        assertEquals("old-a", Files.readString(modsDir.resolve("a.jar")), "captured file restored to pre-update bytes")
        assertFalse(Files.exists(modsDir.resolve("b.jar")), "apply-added file removed")
        assertEquals(false, repo.get("1")?.followLatest, "recovered instance is pinned")
        assertEquals("5", repo.get("1")?.pinnedPackVersion, "to the build it had")
        assertEquals(900, repo.get("1")?.playtimeSeconds, "and nothing else is wound back with it")
        assertEquals("after", repo.get("1")?.notes)
        assertTrue(journal.listPending().isEmpty(), "marker cleared")
        assertTrue(snapshots.list(dir).isEmpty(), "snapshot consumed")
    }

    @Test
    fun `a rollback interrupted by shutdown keeps its marker for the next start`() = runTest {
        val dataDir = Files.createTempDirectory("rec3")
        val dir = "industrial"
        val clientDir = dataDir.resolve("instances").resolve(dir)
        val modsDir = clientDir.resolve("mods")
        Files.createDirectories(modsDir)
        Files.writeString(modsDir.resolve("a.jar"), "old-a")

        val snapshots = PackSnapshotService(dataDir, json)
        val journal = ApplyJournal(dataDir, json)
        val managed = setOf("mods/a.jar")
        val snap = snapshots.capture(clientDir, instance("1", dir), managed, "snap-1", 100L)
        Files.writeString(modsDir.resolve("a.jar"), "new-a")
        val entry = PendingApply("1", dir, snap.id, "5", "6", managed.toList(), 100L)
        journal.begin(entry)

        val recovery = ApplyRecovery(snapshots, CancellingRepo(instance("1", dir)), journal, dataDir, InstanceWorkRegistry())
        val outcome = runCatching { recovery.recoverInterrupted() }

        assertTrue(outcome.exceptionOrNull() is CancellationException, "the cancellation must propagate, not be logged as a failure")
        assertEquals(
            listOf(entry), journal.listPending(),
            "the marker is the only thing that brings the next start back to this instance",
        )
    }

    /**
     * Recovery and the auto-update pass meet on one instance lock, and the lock says
     * nothing about who goes first. When the update got it, it committed and cleared
     * the marker, and a recovery working from the listing it took before waiting
     * restored the older snapshot over the build that had just landed.
     */
    @Test
    fun `a marker cleared while recovery waited for the lock is not rolled back`() = runTest {
        val dataDir = Files.createTempDirectory("rec4")
        val dir = "industrial"
        val clientDir = dataDir.resolve("instances").resolve(dir)
        val modsDir = clientDir.resolve("mods")
        Files.createDirectories(modsDir)
        Files.writeString(modsDir.resolve("a.jar"), "old-a")

        val snapshots = PackSnapshotService(dataDir, json)
        val journal = ApplyJournal(dataDir, json)
        val managed = setOf("mods/a.jar")
        val snap = snapshots.capture(clientDir, instance("1", dir), managed, "snap-1", 100L)
        journal.begin(PendingApply("1", dir, snap.id, "5", "6", managed.toList(), 100L))

        // Something else holds the instance, and finishes its update while recovery
        // is queued behind it.
        val release = CompletableDeferred<Unit>()
        launch {
            DirectoryLock.withLock(clientDir) {
                release.await()
                Files.delete(modsDir.resolve("a.jar"))
                Files.writeString(modsDir.resolve("a.jar"), "committed-a")
                journal.complete(dir)
            }
        }
        advanceUntilIdle()

        val recovery = ApplyRecovery(snapshots, FakeRepo(), journal, dataDir, InstanceWorkRegistry(), io = StandardTestDispatcher(testScheduler))
        var recovered: List<String>? = null
        launch { recovered = recovery.recoverInterrupted() }
        advanceUntilIdle()
        release.complete(Unit)
        advanceUntilIdle()

        assertEquals(emptyList(), recovered)
        assertEquals("committed-a", Files.readString(modsDir.resolve("a.jar")), "the update that landed stays")
    }

    /**
     * A phone makes the shell again for every new Activity, and the desktop after a
     * crash reload, in a process whose reattach may still be fetching its archive.
     * Only the first pass of a process finds archives that belong to nobody.
     */
    @Test
    fun `only the first pass of a process clears the kept reattach archives`() = runTest {
        val dataDir = Files.createTempDirectory("rec5")
        val recovery = ApplyRecovery(PackSnapshotService(dataDir, json), FakeRepo(), ApplyJournal(dataDir, json), dataDir, InstanceWorkRegistry())
        val leftover = Files.createDirectories(reattachArchiveDir(dataDir, "old").resolve("preview-1"))

        recovery.recoverInterrupted()
        assertFalse(Files.exists(leftover), "what a past process kept goes at the first start")

        val running = Files.createDirectories(reattachArchiveDir(dataDir, "inst").resolve("apply-1"))
        Files.writeString(running.resolve("pack.mrpack"), "half")
        recovery.recoverInterrupted()
        assertTrue(Files.exists(running.resolve("pack.mrpack")), "a reattach running in this process keeps its archive")
    }

    @Test
    fun `recoverInterrupted clears the marker when the snapshot is gone`() = runTest {
        val dataDir = Files.createTempDirectory("rec2")
        val journal = ApplyJournal(dataDir, json)
        journal.begin(PendingApply("1", "gone", "missing-snap", "5", "6", listOf("mods/a.jar"), 100L))

        val recovered = ApplyRecovery(PackSnapshotService(dataDir, json), FakeRepo(), journal, dataDir, InstanceWorkRegistry()).recoverInterrupted()

        assertTrue(recovered.isEmpty())
        assertTrue(journal.listPending().isEmpty(), "unrecoverable marker cleared so it does not loop every boot")
    }

    /** The marker used to go after one failure, and a game that held a file at that start left the pack between two builds for good. */
    @Test
    fun `a rollback that fails is tried at three starts and then left to a restore by hand`() = runTest {
        val dataDir = Files.createTempDirectory("rec6")
        val dir = "industrial"
        val clientDir = dataDir.resolve("instances").resolve(dir)
        Files.createDirectories(clientDir.resolve("mods"))
        Files.writeString(clientDir.resolve("mods/a.jar"), "old-a")
        val snapshots = PackSnapshotService(dataDir, json)
        val journal = ApplyJournal(dataDir, json)
        val repo = FakeRepo().also { it.put(instance("1", dir)) }
        val snap = snapshots.capture(clientDir, instance("1", dir), setOf("mods/a.jar"), "snap-1", 100L)
        val held = dataDir.resolve("snapshots").resolve(dir).resolve("snap-1/files/mods/a.jar")
        val aside = Files.move(held, dataDir.resolve("aside.jar"))
        journal.begin(PendingApply("1", dir, snap.id, "5", "6", listOf("mods/a.jar"), 100L))
        suspend fun start() = ApplyRecovery(snapshots, repo, journal, dataDir, InstanceWorkRegistry()).recoverInterrupted()

        assertTrue(start().isEmpty())
        assertEquals(listOf(1), journal.listPending().map { it.tries })
        assertTrue(start().isEmpty())
        assertEquals(listOf(2), journal.listPending().map { it.tries })
        assertTrue(start().isEmpty())
        assertTrue(journal.listPending().isEmpty(), "not for ever")
        assertEquals(listOf("snap-1"), snapshots.list(dir).map { it.id }, "the snapshot stays")

        journal.begin(PendingApply("1", dir, snap.id, "5", "6", listOf("mods/a.jar"), 100L, tries = 2))
        Files.move(aside, held)
        assertEquals(listOf(dir), start(), "what stood in the way is gone")
        assertEquals("old-a", Files.readString(clientDir.resolve("mods/a.jar")))
    }
}
