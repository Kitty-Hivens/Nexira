package dev.hivens.core.api.interfaces

import dev.hivens.core.api.dto.smrt.SmrtAssetEntry
import dev.hivens.core.api.dto.smrt.SmrtModEntry
import dev.hivens.core.api.dto.smrt.SmrtPackManifest
import dev.hivens.pack.content.ModRoster
import dev.hivens.pack.content.PendingVariants
import dev.hivens.transfer.RepairReport
import java.nio.file.Path

/**
 * Relabels already-downloaded pack mods on disk to match an optional-content
 * toggle state (a flip is a `.disabled` rename, no network). The slice of the
 * launcher's sync service the controller's toggle path uses.
 */
interface IPackSyncService {
    /**
     * @return the filenames whose flip could not be applied on disk right now (the
     * file is held open by a live process -- on Windows a running game keeps its mod
     * jars locked). Each is written down beside the instance and carried out by
     * [PendingVariants.settle] at the next launch. An empty list means every flip landed.
     */
    fun relabel(clientDir: Path, mods: List<SmrtModEntry>, enabledState: Map<String, Boolean>): List<String>

    /**
     * [relabel] for the assets a player may switch off, by `dest` in [assetState].
     * Answers with the dests whose move could not land now.
     */
    fun relabelAssets(clientDir: Path, assets: List<SmrtAssetEntry>, assetState: Map<String, Boolean>): List<String> = emptyList()

    /**
     * Measures the instance against [manifest] and fetches whatever does not match.
     *
     * On the launch path this is what a failed [ModRoster.enforce] leads to. An
     * instance can fall behind the pack it claims to be without anyone editing it:
     * a launcher that could not install some entry now can, and the files it
     * skipped are still the ones on disk. The verdict alone would send that launch
     * on without a token and say nothing, while the fix is a download the launcher
     * is perfectly able to make.
     *
     * Throws whatever the network throws. The caller decides what an unreachable
     * mirror means for the launch, because that answer differs between a launch,
     * which can go on unverified, and a repair the user asked for, which cannot.
     */
    suspend fun verifyAndRepair(
        clientDir: Path,
        manifest: SmrtPackManifest,
        enabledState: Map<String, Boolean> = emptyMap(),
        /** The assets the player switched off and on, by `dest`. Absent is on. */
        assetState: Map<String, Boolean> = emptyMap(),
        progress: ((current: Int, total: Int, path: String) -> Unit)? = null,
    ): RepairReport
}
