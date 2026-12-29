package dev.hivens.pack.apply

import dev.hivens.packs.api.PackRepository
import dev.hivens.manifest.FileManifest
import dev.hivens.packs.api.PackInstance
import dev.hivens.files.DirectoryLock
import dev.hivens.packs.api.PackSnapshot
import dev.hivens.pack.content.PackFileRecord
import dev.hivens.pack.content.managedRealPaths
import java.nio.file.Path
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Rolls a pack back to one of its snapshots with nothing from its source, for a pack whose
 * source cannot be asked: its module is not loaded, or it brings no updater.
 *
 * A snapshot holds the files and the record of the build it was taken on, so putting it
 * back needs no source, as the startup recovery puts one back. What the restore may
 * remove is every file the record says a build placed, from a manifest or from an
 * archive, since which of the two this pack's source used is the source's to say. The
 * names of switchable files stay as restored, and the next update or sync of a loaded
 * source puts them under the names the player's choice gives them.
 */
class SnapshotRollback(
    private val snapshots: PackSnapshotService,
    private val repository: PackRepository,
    journal: ApplyJournal,
    private val dataDir: Path,
) {
    private val rollback = PackRollback(snapshots, repository)
    private val guard = ApplyGuard(snapshots, journal, repository)

    /** Snapshots [instance] can be rolled back to, newest first. */
    fun list(instance: PackInstance): List<PackSnapshot> = snapshots.list(instance.instanceDirName)

    /**
     * Restores snapshot [snapshotId] of [instance] and its build onto the record, under
     * the instance's lock, pinned the way every rollback pins. Returns the record as written.
     *
     * Every update path's manual rollback is this one: the restore may remove what the
     * record says a build placed, from a manifest or from an archive, so it holds for a
     * pack of any source.
     *
     * It is an apply like any other: a snapshot of what stands now is taken first, so a
     * rollback can be taken back, and one cut short is undone at the next start.
     */
    suspend fun rollback(instance: PackInstance, snapshotId: String): PackInstance {
        val clientDir = instance.folderIn(dataDir)
        return DirectoryLock.withLock(clientDir) {
            withContext(Dispatchers.IO) {
                val current = repository.get(instance.id) ?: throw InstanceRemovedException(instance)
                val managed = managedRealPaths(null, current.installedManifest ?: FileManifest()) +
                    PackFileRecord.read(clientDir).keys + PackFileRecord.FILE_NAME
                val target = snapshots.list(current.instanceDirName).firstOrNull { it.id == snapshotId }
                guard.apply(
                    clientDir = clientDir,
                    instance = current,
                    managed = managed + snapshots.pathsOf(current.instanceDirName, snapshotId),
                    fromVersion = current.installedVersion,
                    toVersion = target?.fromVersion ?: snapshotId,
                    reattach = snapshots.takenByReattach(current.instanceDirName, snapshotId),
                ) {
                    rollback.putBack(clientDir, current.id, current.instanceDirName, snapshotId, managed, pin = true, chosen = true)
                        ?: throw InstanceRemovedException(instance)
                }
            }
        }
    }
}
