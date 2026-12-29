package dev.hivens.pack.apply

import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackRepository
import java.nio.file.Path

/**
 * Puts a pack back on one of its snapshots: the files into its folder and the build onto its record.
 *
 * Every way back goes through here: an apply that failed, one a crash cut short and recovered at the next start, and
 * a rollback the player asked for. What differs between them is decided by the caller: which paths the restore may
 * remove, whether the pack stops following the latest build, and whether the snapshot is spent.
 */
class PackRollback(
    private val snapshots: PackSnapshotService,
    private val repository: PackRepository,
) {
    /**
     * Restores snapshot [snapshotId] of the instance in [clientDir] and writes its build onto record [instanceId].
     *
     * The caller holds the instance's lock. [managed] are the paths the restore may remove where the snapshot does not
     * hold them. A snapshot a reattach took puts back where the pack came from as well, see [withBuildOf]. [pin] stops
     * the pack following the latest build, so the update just undone is not applied again on the next pass. [chosen] is a
     * rollback the player asked for, see [PackSnapshotService.restore].
     *
     * Answers the record as written, or null where it was deleted. The snapshot stays.
     */
    suspend fun putBack(
        clientDir: Path,
        instanceId: String,
        instanceDirName: String,
        snapshotId: String,
        managed: Set<String>,
        pin: Boolean,
        chosen: Boolean = false,
    ): PackInstance? {
        // Read before the restore: a caller that spends the snapshot deletes it right after.
        val reattach = snapshots.takenByReattach(instanceDirName, snapshotId)
        val restored = snapshots.restore(clientDir, instanceDirName, snapshotId, managed, chosen)
        return repository.update(instanceId) { record ->
            val rolled = record.withBuildOf(restored, provenance = reattach)
            if (pin) rolled.copy(followLatest = false) else rolled
        }
    }
}
