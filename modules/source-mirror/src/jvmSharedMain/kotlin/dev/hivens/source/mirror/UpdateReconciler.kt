package dev.hivens.source.mirror

import dev.hivens.packs.api.UpdatePlan
import dev.hivens.manifest.FileManifest
import dev.hivens.manifest.flatten
import dev.hivens.pack.content.PlayersOwn

/**
 * Set-diffs a pack update. The hash-triple (BASE = [baseline], THEIRS = [target],
 * MINE = [current]) decides each path:
 *  - target-only            -> add
 *  - target != disk, mine==base (or no base) -> update (safe overwrite)
 *  - target != disk, mine!=base AND theirs==base -> keep mine, in no list
 *  - target != disk, mine!=base AND theirs!=base -> conflict (keep mine, pack's as .new)
 *  - baseline-only, mine==base -> delete (safe); mine!=base -> keep (user edit survives)
 *  - protected path -> skipped, never written or deleted
 *  - a path the baseline does not name, on disk with other bytes -> conflict, since a build that begins to ship it finds
 *    a file of the player's. With no baseline at all nothing is known of any, and it is an update
 *  - a world the player has -> skipped whole, whatever the build ships of it
 *
 * This reconciles ASSETS -- configs, resource packs, the server list. Mod jars go
 * through [reconcileMods], which deliberately answers the mine!=base/theirs==base
 * case the other way: a jar is what the loader executes, so it belongs to the
 * manifest rather than to whoever last wrote to `mods/`.
 */
object UpdateReconciler {
    fun reconcile(
        baseline: FileManifest?,
        target: FileManifest,
        current: FileManifest,
        isProtected: (String) -> Boolean = { false },
    ): UpdatePlan {
        val base = baseline?.flatten() ?: emptyMap()
        val tgt = target.flatten()
        val cur = current.flatten()

        val toAdd = ArrayList<String>()
        val toUpdate = ArrayList<String>()
        val toDelete = ArrayList<String>()
        val conflicts = ArrayList<String>()
        val skippedProtected = ArrayList<String>()
        val worlds = cur.keys.mapNotNullTo(HashSet(), PlayersOwn::worldOf)
        fun leftAlone(path: String) = isProtected(path) || PlayersOwn.worldOf(path)?.let { it in worlds } == true

        // Forward pass: everything the target version wants on disk.
        for ((path, want) in tgt) {
            if (leftAlone(path)) { skippedProtected += path; continue }
            val onDisk = cur[path]
            when {
                onDisk == null -> toAdd += path
                hashEq(onDisk.sha1, want.sha1) -> Unit // already up to date
                else -> {
                    val baseHash = base[path]?.sha1
                    val userEdited = !baseHash.isNullOrEmpty() && !hashEq(onDisk.sha1, baseHash)
                    val packChanged = baseHash.isNullOrEmpty() || !hashEq(want.sha1, baseHash)
                    when {
                        // THEIRS == BASE: the pack is shipping the same bytes it always
                        // did, so the difference on disk is entirely the user's. There
                        // is nothing to merge and nothing to warn about -- writing the
                        // target here would revert an edit the update never asked to
                        // touch, which is what made the protected-path list look load
                        // bearing.
                        userEdited && !packChanged -> Unit
                        userEdited || (baseline != null && baseHash == null && !path.startsWith("mods/")) -> conflicts += path
                        else -> toUpdate += path
                    }
                }
            }
        }

        // Reverse pass: files the baseline shipped that the target dropped.
        for ((path, baseData) in base) {
            if (path in tgt) continue
            if (leftAlone(path)) { skippedProtected += path; continue }
            val onDisk = cur[path] ?: continue          // already gone
            if (hashEq(onDisk.sha1, baseData.sha1)) toDelete += path
            // else: the user modified a now-removed file -> keep it.
        }

        return UpdatePlan(toAdd, toUpdate, toDelete, conflicts, skippedProtected)
    }

    private fun hashEq(a: String?, b: String?): Boolean =
        !a.isNullOrEmpty() && a.equals(b, ignoreCase = true)
}
