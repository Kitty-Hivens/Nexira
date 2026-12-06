package dev.hivens.core.api.interfaces

import dev.hivens.core.api.dto.smrt.SmrtAssetEntry
import dev.hivens.core.api.dto.smrt.SmrtModEntry
import dev.hivens.core.api.dto.smrt.SmrtPackManifest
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
     * [settlePending] at the next launch. An empty list means every flip landed.
     */
    fun relabel(clientDir: Path, mods: List<SmrtModEntry>, enabledState: Map<String, Boolean>): List<String>

    /**
     * [relabel] for the assets a player may switch off, by `dest` in [assetState].
     * Answers with the dests whose move could not land now.
     */
    fun relabelAssets(clientDir: Path, assets: List<SmrtAssetEntry>, assetState: Map<String, Boolean>): List<String> = emptyList()

    /**
     * Carries out the renames and removals a mod's two names were left owing
     * because a process held the file at the time, and answers with the mods
     * still owed something.
     *
     * Run before a launch checks the roster. The game that held the file has
     * exited by then, and nothing else would ever get to it: a launch runs no sync,
     * so a switched-off mod whose jar could not be moved went on loading.
     */
    suspend fun settlePending(clientDir: Path): List<String> = emptyList()

    /**
     * Holds an installed instance to the pack it claims to be: deletes everything
     * under `mods/` the pack does not name, and reports whether the check could be
     * made at all.
     *
     * Called before every spawn, not just on sync, because the gap between two syncs
     * is where a jar gets added by hand. Answers off disk, so an offline launch is
     * held to the same rule.
     *
     * [expected] is the pack's own baseline as `mods/` filename -> sha1, taken from
     * the instance's installed manifest in the registry. It is what makes the check
     * mean anything: the roster file beside the mods answers by NAME and lives in a
     * directory its subject can write, so overwriting a named jar, or adding a line
     * to the roster, both pass it. A digest cannot be talked into agreeing.
     *
     * Null falls back to that roster file, for instances installed before a baseline
     * was recorded. That is the weaker answer and it is deliberate: the alternative
     * is refusing a token to every instance predating the field, which is a support
     * problem rather than a defence.
     *
     * A file whose name is expected and whose content is not is NOT deleted -- the
     * verdict simply fails. Removing it mid-launch would leave the pack incomplete
     * and the game broken in a way that reads as the launcher eating an install; the
     * repair path exists and says what to do.
     */
    suspend fun enforceRoster(clientDir: Path, expected: Map<String, String>? = null): RosterVerdict

    /**
     * The same question [enforceRoster] asks, answered without touching anything.
     *
     * It exists because the only caller that needs the answer DURING a session must
     * not act on it by deleting: the game holds its jars open, and pulling one out
     * from under a running loader breaks the install in a way that reads as the
     * launcher eating it. So the finding is reported and the decision is the
     * caller's.
     *
     * Takes no mutation lock, per that lock's own rule for reads. A relabel landing
     * mid-scan can only rename a jar between its two roster names, and both are in
     * [expected], so it cannot manufacture a finding.
     */
    suspend fun inspectRoster(clientDir: Path, expected: Map<String, String>? = null): RosterInspection

    /**
     * Measures the instance against [manifest] and fetches whatever does not match.
     *
     * On the launch path this is what a failed [enforceRoster] leads to. An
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

/**
 * A read-only reading of `mods/` against what the pack declared.
 *
 * [foreign] is what [RosterVerdict.removed] would have been -- loadable archives the
 * pack does not name -- except that nothing was removed. Separate from that verdict
 * on purpose: "I removed these" and "these are here" are different claims, and a
 * type that can express only the first would have to lie to express the second.
 */
data class RosterInspection(
    val foreign: List<String> = emptyList(),
    /** Named by the pack, present on disk, and not the bytes the pack named. */
    val mismatched: List<String> = emptyList(),
    /** Named by the pack, present on disk, and not readable -- checked, not judged. */
    val unreadable: List<String> = emptyList(),
    /** False when there was no roster to check against, which is not the same as a clean one. */
    val checkable: Boolean = true,
) {
    val isClean: Boolean get() = foreign.isEmpty() && mismatched.isEmpty() && unreadable.isEmpty()

    /** Everything worth naming in a message, foreign content first. */
    val findings: List<String> get() = foreign + mismatched + unreadable
}

/**
 * Outcome of holding an instance to its pack.
 *
 * [verified] false means the instance was NOT brought in line with the pack, for
 * either of two reasons, and both deny the launch a session token.
 *
 * The first is that there was no roster to check against -- an instance from before
 * the file existed, or one whose roster could not be read. Nothing is deleted in that
 * case (an empty roster is indistinguishable from "the pack has no mods", and acting
 * on the guess would empty a working instance).
 *
 * The second is [blocked]: files the roster does not name that could not be removed --
 * read-only, denied by permissions, or held open. That is not a technicality. Making
 * the file undeletable is precisely how one keeps something in `mods/` across a launch,
 * so a failed delete has to read as "this instance is not what the pack says it is",
 * never as "nothing to remove".
 *
 * [mismatched] and [unreadable] both also deny the token, and they are still kept
 * apart, because only one of them is a finding about the player. A file that would
 * not open says nothing about its contents, and the launcher has no business saying
 * otherwise in a log the player reads.
 */
data class RosterVerdict(
    val verified: Boolean,
    val removed: List<String> = emptyList(),
    val blocked: List<String> = emptyList(),
    /** Named by the pack, present on disk, and not the bytes the pack named. */
    val mismatched: List<String> = emptyList(),
    /** Named by the pack, present on disk, and not readable -- checked, not judged. */
    val unreadable: List<String> = emptyList(),
)
