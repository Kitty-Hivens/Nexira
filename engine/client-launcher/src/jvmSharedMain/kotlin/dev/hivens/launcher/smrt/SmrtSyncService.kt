package dev.hivens.launcher.smrt

import dev.hivens.pack.content.PendingVariants
import dev.hivens.pack.content.InstanceState
import dev.hivens.pack.content.ModRoster
import dev.hivens.pack.content.OffName
import dev.hivens.core.api.dto.smrt.SmrtAssetEntry
import dev.hivens.core.api.dto.smrt.SmrtModEntry
import dev.hivens.core.api.dto.smrt.SmrtPackManifest
import dev.hivens.core.api.dto.smrt.SmrtSource
import dev.hivens.core.api.interfaces.IPackSyncService
import dev.hivens.core.diag.ActionRing
import dev.hivens.files.AtomicFiles
import dev.hivens.files.DirectoryLock
import dev.hivens.files.fileOpRetry
import dev.hivens.files.resolveWithinRoot
import dev.hivens.transfer.Digest
import dev.hivens.transfer.RepairReport
import dev.hivens.transfer.DigestAlgorithm
import dev.hivens.transfer.of
import dev.hivens.transfer.Transfer
import dev.hivens.transfer.TransferEngine
import dev.hivens.packs.api.UpdatePlan
import dev.hivens.launcher.modrinth.ModrinthClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.io.IOException
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/**
 * v2-manifest sync. Speaks the smrt mirror's flat `mods[] + assets[]` shape with
 * a per-entry source pointer.
 *
 * Throws on any download error or sha1 mismatch. The caller does not
 * get a partial-success indicator: a mirror failure surfaces rather than
 * leaving an instance that only looks installed.
 */
class SmrtSyncService(
    private val modrinth: ModrinthClient,
    private val transfers: TransferEngine,
    /** What `mods/` is held to once a pack is placed. */
    private val roster: ModRoster = ModRoster(),
) : IPackSyncService {
    private val log = LoggerFactory.getLogger(SmrtSyncService::class.java)

    /**
     * Places [manifest] on disk under [clientDir].
     *
     * The build is the caller's to choose, and it is handed over rather than named:
     * this used to take a packId and fetch the pack's CURRENT manifest itself, so a
     * user who picked an older build from the version list got that build recorded
     * everywhere -- the pin, the baseline, the optional-content defaults -- and the
     * latest build's bytes on disk. Every other manifest read in the launcher
     * already branches on the pin; this one could not, because it was never told
     * there was one.
     *
     * [enabledState] maps a mod `filename` to whether it should be active.
     * Required mods are always active regardless; an optional absent from the
     * map falls back to its manifest `default_enabled`. Empty map = install
     * every mod at its manifest default (the pre-toggle behaviour).
     *
     * [assetState] does the same for the assets the player may switch off, by
     * `dest`, see [SmrtAssetEntry.toggleable]. Absent is on.
     */
    suspend fun sync(
        manifest: SmrtPackManifest,
        clientDir: Path,
        progress: ((current: Int, total: Int, filename: String) -> Unit)? = null,
        enabledState: Map<String, Boolean> = emptyMap(),
        assetState: Map<String, Boolean> = emptyMap(),
    ) = withContext(Dispatchers.IO) {
        // Serialize against a concurrent structural mutation of this instance (an
        // optional-content toggle relabel), so a rename can't land between the
        // existence check and the move below. Reads are not gated -- they open
        // delete-shared and cannot corrupt a rename.
        DirectoryLock.withLock(clientDir) {
            log.info(
                "smrt sync: pack={}, pack_version={}, mods={}, assets={}",
                manifest.packId, manifest.packVersion,
                manifest.mods.size, manifest.assets.size,
            )

            if (manifest.schemaVersion != EXPECTED_SCHEMA) {
                throw IOException(
                    "smrt mirror manifest schema_version=${manifest.schemaVersion}, " +
                        "expected $EXPECTED_SCHEMA. Update Nexira or the mirror version mismatched."
                )
            }

            Files.createDirectories(clientDir)

            // Which source laid this instance out last. SC used mods/<mcversion>/,
            // the mirror uses a flat mods/ -- worth a line in the log when it changes,
            // since a duplicate coremod from the old layout is a stack overflow rather
            // than a visible error. The sweep below needs no special case for it: it
            // removes archives the manifest does not name wherever they sit.
            val marker = clientDir.resolve(InstanceState.SYNC_SOURCE)
            val previousSource = readSourceMarker(marker)
            if (previousSource != SOURCE_MIRROR) {
                log.info("smrt sync: source is now {} (was {})", SOURCE_MIRROR, previousSource ?: "<none>")
            }

            // Planned first, fetched together. A pack is a hundred files of wildly
            // different sizes, and one request at a time meant a 300 MB resource pack
            // stalled every mod behind it -- the plan lets the engine overlap them and
            // split the large ones into blocks.
            val sink = PlanSink()
            val stuck = mutableListOf<Path>()
            for (mod in manifest.mods) {
                val enabled = mod.isOn(enabledState)
                sink.accept("$MODS_PREFIX${mod.filename}", planMod(mod, clientDir, enabled, stuck))
            }
            val assetStuck = mutableListOf<Path>()
            for (asset in manifest.assets) {
                sink.accept(asset.dest, planAsset(asset, clientDir, assetState[asset.dest] ?: true, assetStuck))
            }
            // An install that could not place everything still places the rest, which
            // is the older decision and the right one. What was missing was anyone
            // saying so outside the log: the pack then reaches the game short of a mod
            // and the loader, or the server, is what brings it up.
            reportUnfetchable(manifest.packId, sink.unfetchable)
            transfers.fetchAll(sink.transfers) { p -> progress?.invoke(p.filesDone, p.filesTotal, p.current) }
            settleStuck(clientDir, manifest.packId, stuck, manifest.mods.map { it.filename })
            settleStuckAssets(manifest.packId, assetStuck)

            // Drop manifest-removed mods and any other archive the manifest
            // does not name. Only top-level mods/{expected_filename} entries
            // survive.
            // One rule for both cases. The old split -- wipe everything on a source
            // change, drop stray jars otherwise -- dates from the clients era, where
            // SC laid mods out under mods/<mcversion>/ and a duplicate coremod loaded
            // twice. Since the sweep only ever removes archives the manifest does not
            // name, the migration case needs nothing extra.
            roster.prune(clientDir, digestsOf(manifest))

            writeSourceMarker(marker, SOURCE_MIRROR)
            roster.write(clientDir, digestsOf(manifest).keys)
        }
    }

    /** The build's own files in `mods/`, each name with its digest: the roster it is held to. */
    private fun digestsOf(manifest: SmrtPackManifest): Map<String, String> =
        manifest.mods.associate { it.filename to it.sha1 }

    /** Whether the player's choice in [enabledState] has this mod on. One it does not name is as the manifest says. */
    private fun SmrtModEntry.isOn(enabledState: Map<String, Boolean>): Boolean =
        enabledState[filename] ?: (required || defaultEnabled)

    /**
     * Checks an installed pack against [manifest] and puts right whatever does not
     * match, fetching as little as the evidence allows.
     *
     * Two stages, and the split is about what a check may cost. Everything is first
     * measured locally against the manifest's size and sha1 -- the same test a
     * re-sync uses -- because a `modrinth` entry has to be resolved through an API
     * call before it even has a URL, and doing that for a hundred intact mods would
     * put a hundred requests behind a button that should mostly find nothing wrong.
     * Only what fails that test is handed to the engine, which compares it block by
     * block against the map taken when the file was installed and pulls just the
     * blocks that differ.
     *
     * The consequence is that a damaged file is read twice: once to notice, once to
     * locate. For a repair the user asked for, that is the right trade -- the
     * alternative is an API round trip per entry every time.
     *
     * Protected paths are left alone. A config the user edited is not damage.
     */
    override suspend fun verifyAndRepair(
        clientDir: Path,
        manifest: SmrtPackManifest,
        enabledState: Map<String, Boolean>,
        assetState: Map<String, Boolean>,
        progress: ((current: Int, total: Int, path: String) -> Unit)?,
    ): RepairReport = withContext(Dispatchers.IO) {
        DirectoryLock.withLock(clientDir) {
            val total = manifest.mods.size + manifest.assets.size
            // Keyed the way the engine keys its own half of this report, by the name
            // of the file that would have landed. One report, one language: a repair
            // that named some entries by path and others by filename would read as
            // two different things having gone wrong.
            val sink = PlanSink()
            val stuck = mutableListOf<Path>()
            for (mod in manifest.mods) {
                val enabled = mod.isOn(enabledState)
                val name = if (enabled) mod.filename else OffName.of(mod.filename)
                sink.accept(name, planMod(mod, clientDir, enabled, stuck))
            }
            val assetStuck = mutableListOf<Path>()
            for (asset in manifest.assets) {
                sink.accept(asset.dest.substringAfterLast('/'), planAsset(asset, clientDir, assetState[asset.dest] ?: true, assetStuck))
            }
            val suspect = sink.transfers
            log.info("repair: pack={}, {} of {} entries need a closer look", manifest.packId, suspect.size, total)
            val report = transfers.verifyAndRepair(suspect) { p ->
                progress?.invoke(p.filesDone, p.filesTotal, p.current)
            }
            settleStuck(clientDir, manifest.packId, stuck, manifest.mods.map { it.filename })
            settleStuckAssets(manifest.packId, assetStuck)
            // A verify is a full comparison against the manifest, so it is exactly the
            // moment the instance can be vouched for -- write the roster here too.
            // Without this, "verify and repair" checked every file and still left the
            // instance unverified at launch, which is not a distinction anyone can be
            // expected to guess.
            //
            // Only when the repair actually finished, though: a run that could not
            // fetch half the pack has not established anything, and vouching for it
            // would hand the next launch a token over an instance still missing files.
            //
            // An entry nothing can fetch counts against the run exactly like one the
            // transfer could not finish. It is absent from the instance either way,
            // and the difference (nobody may serve it, rather than the attempt broke)
            // belongs in the reason beside its name, not in whether the pack is called
            // whole. Reporting it intact was how a repair told the player their pack
            // was fine while a mod was missing from it.
            val failed = report.failed + sink.unfetchable
            if (failed.isEmpty()) {
                roster.write(clientDir, digestsOf(manifest).keys)
            } else {
                log.warn("repair: {} entr(ies) still unresolved -- instance stays unverified: {}", failed.size, failed.keys)
            }

            // Everything the local check cleared counts as intact: it was measured
            // against the same manifest, just without a round trip. What could not be
            // fetched was measured too, and failed.
            report.copy(
                checked = total,
                intact  = total - suspect.size - sink.unfetchable.size + report.intact,
                failed  = failed,
            )
        }
    }

    /**
     * Applies a precomputed [UpdateReconciler] plan against an already-fetched
     * [manifest]. The CALLER must hold [DirectoryLock] for [clientDir]:
     * this method deliberately does not take it, because [sync] does and the lock
     * is not reentrant; the update driver holds it across scan + reconcile + apply.
     *
     * - toAdd / toUpdate: download the target file. For a mod, [enabledState]
     *   decides active (`mods/<name>`) vs disabled (`mods/<name>.disabled`) and the
     *   stale variant is dropped first, so a user's optional-off choice is kept.
     * - conflicts: the pack's version is written beside the user's edit as
     *   `<path>.new`; the user's file is never overwritten.
     * - toDelete: removed (both variants for a mod path).
     * - skippedProtected: never touched.
     *
     * sha1 is verified after every download (a mod mismatch throws and drops the bad
     * bytes), same as [sync].
     *
     * An asset the player may switch off is placed by [assetState] the same way, so
     * a resource pack they turned off arrives turned off in its new build, and the
     * `.disabled` copy of one the pack retired goes with it.
     */
    suspend fun applyUpdate(
        clientDir: Path,
        manifest: SmrtPackManifest,
        plan: UpdatePlan,
        enabledState: Map<String, Boolean> = emptyMap(),
        progress: ((current: Int, total: Int, path: String) -> Unit)? = null,
        assetState: Map<String, Boolean> = emptyMap(),
    ) = withContext(Dispatchers.IO) {
        val index = buildEntryIndex(manifest)
        val mods = manifest.mods.associateBy { it.filename }
        val offNamed = manifest.assets.filter { it.hasOffName }.associateBy { it.dest }
        val assetStuck = mutableListOf<Path>()
        val total = plan.toAdd.size + plan.toUpdate.size + plan.conflicts.size + plan.toDelete.size
        var current = 0

        // Same shape as a full sync: the local moves and drops happen while the plan
        // is built, then everything that needs the network goes in one batch.
        val sink = PlanSink()
        val stuck = mutableListOf<Path>()
        for (path in plan.toAdd + plan.toUpdate) {
            val entry = index[path] ?: continue
            if (path.startsWith(MODS_PREFIX)) {
                val filename = path.removePrefix(MODS_PREFIX)
                // An asset the pack places under mods/ is no mod and has no switch.
                val enabled = mods[filename]?.isOn(enabledState) ?: true
                val active = resolveSafe(clientDir, path, "mod $filename")
                val disabled = resolveSafe(clientDir, OffName.of(path), "mod $filename")
                val dest = if (enabled) active else disabled
                val stale = if (enabled) disabled else active
                // Kept, not dropped: see planMod. An update of a mod the player
                // switched off is exactly where the stale variant IS the active jar.
                // `add`, not `+=`: a Path is itself an Iterable<Path>, so the operator
                // resolves to the one that appends its ELEMENTS and returns a new list.
                runCatching { fileOpRetry("update drop stale $filename") { Files.deleteIfExists(stale) } }
                    .onFailure { stuck.add(stale) }
                sink.accept(path, plan(dest, entry.sha1, entry.size, entry.source, "mod $filename"))
            } else if (path in offNamed) {
                val enabled = offNamed.getValue(path).let { !it.toggleable || (assetState[path] ?: true) }
                val active = resolveSafe(clientDir, path, "asset $path")
                val disabled = resolveSafe(clientDir, OffName.of(path), "asset $path")
                runCatching { fileOpRetry("update drop stale $path") { Files.deleteIfExists(if (enabled) disabled else active) } }
                    .onFailure { assetStuck.add(if (enabled) disabled else active) }
                sink.accept(path, plan(if (enabled) active else disabled, entry.sha1, entry.size, entry.source, "asset $path"))
            } else {
                val dest = resolveSafe(clientDir, path, "asset $path")
                sink.accept(path, plan(dest, entry.sha1, entry.size, entry.source, "asset $path"))
            }
        }

        for (path in plan.conflicts) {
            val entry = index[path] ?: continue
            val dest = resolveSafe(clientDir, "$path.new", "conflict $path")
            sink.accept("$path.new", plan(dest, entry.sha1, entry.size, entry.source, "conflict $path"))
        }

        reportUnfetchable(manifest.packId, sink.unfetchable)
        val fetches = sink.transfers
        transfers.fetchAll(fetches) { p ->
            progress?.invoke(p.filesDone, total, p.current)
        }
        current = fetches.size
        // Before the relabel below, which declines while both names exist and would
        // otherwise leave the switched-off mod loading under its active name.
        settleStuck(
            clientDir,
            manifest.packId,
            stuck,
            (plan.toAdd + plan.toUpdate).filter { it.startsWith(MODS_PREFIX) }.map { it.removePrefix(MODS_PREFIX) },
        )

        for (path in plan.toDelete) {
            current++
            progress?.invoke(current, total, path)
            val target = resolveSafe(clientDir, path, "prune $path")
            val _ = runCatching { fileOpRetry("update prune $path") { Files.deleteIfExists(target) } }
            // A retired mod or switchable asset may be sitting under its off name.
            if (OffName.appliesTo(path)) {
                val disabled = resolveSafe(clientDir, OffName.of(path), "prune $path")
                val _ = runCatching { fileOpRetry("update prune $path disabled") { Files.deleteIfExists(disabled) } }
            }
        }
        settleStuckAssets(manifest.packId, assetStuck)

        // Place every mod at active / .disabled per enabledState even when its bytes did
        // not change: an optional flipped to required (or back) has no toAdd/toUpdate entry
        // but must still move, or a now-required mod would launch missing.
        relabel(clientDir, manifest.mods, enabledState)
        relabelAssets(clientDir, manifest.assets, assetState)

        roster.write(clientDir, digestsOf(manifest).keys)
    }

    private data class ResolvableEntry(val source: SmrtSource, val sha1: String, val size: Long)

    /**
     * What a pass over one manifest entry decided.
     *
     * Three outcomes rather than a nullable transfer, because two of them used to
     * arrive as the same `null`: the file is already right, and there is no way to
     * obtain it at all. A repair counted both as intact, so a pack missing a mod
     * nobody may serve came back reported whole, which is worse than the gap it
     * was hiding.
     */
    private sealed interface Planned {
        /** Fetch it. */
        data class Fetch(val transfer: Transfer) : Planned

        /** The bytes on disk are the ones the manifest names. */
        data object UpToDate : Planned

        /** Nothing here can produce this file, in words a player is meant to read. */
        data class Unfetchable(val reason: String) : Planned
    }

    /**
     * What one pass planned, collected: the transfers to run, and the entries
     * nothing could produce.
     *
     * Every caller has to answer all three outcomes, and they answer them the same
     * way, so the sorting lives here instead of in each of them. [name] is the
     * caller's to choose, because the two audiences differ: a repair report has to
     * name an entry the way the transfer engine names the other half of the same
     * report, while a log line about an install is read against manifest paths.
     */
    private class PlanSink {
        val transfers = ArrayList<Transfer>()
        val unfetchable = LinkedHashMap<String, String>()

        fun accept(name: String, planned: Planned) {
            when (planned) {
                is Planned.Fetch -> transfers += planned.transfer
                is Planned.Unfetchable -> unfetchable[name] = planned.reason
                Planned.UpToDate -> Unit
            }
        }
    }

    private fun buildEntryIndex(manifest: SmrtPackManifest): Map<String, ResolvableEntry> {
        val index = LinkedHashMap<String, ResolvableEntry>()
        for (mod in manifest.mods) index["$MODS_PREFIX${mod.filename}"] = ResolvableEntry(mod.source, mod.sha1, mod.sizeBytes)
        for (asset in manifest.assets) index[asset.dest] = ResolvableEntry(asset.source, asset.sha1, asset.sizeBytes)
        return index
    }

    /**
     * Re-labels already-downloaded optional mods to match [enabledState] with NO
     * network: an active jar that should be off becomes `.disabled` and vice
     * versa. The toggle UI calls this -- the bytes are already on disk, only the
     * name (and thus whether Forge loads it) changes. A variant that is missing
     * on disk is left for the next full sync to fetch.
     */
    override fun relabel(clientDir: Path, mods: List<SmrtModEntry>, enabledState: Map<String, Boolean>): List<String> {
        val modsDir = clientDir.resolve("mods")
        if (!Files.isDirectory(modsDir)) return emptyList()
        val failed = mutableListOf<PendingVariants.Op>()
        val settled = mutableListOf<String>()
        for (mod in mods) {
            val enabled = mod.isOn(enabledState)
            val active = resolveSafe(modsDir, mod.filename, "mod ${mod.filename}")
            val disabled = resolveSafe(modsDir, OffName.of(mod.filename), "mod ${mod.filename}")
            val from = if (enabled) disabled else active
            val to = if (enabled) active else disabled
            when {
                Files.exists(from) && !Files.exists(to) -> runCatching {
                    fileOpRetry("smrt relabel ${mod.filename}") {
                        Files.move(from, to, StandardCopyOption.REPLACE_EXISTING)
                    }
                }.onSuccess { settled += mod.filename }.onFailure {
                    // A lock that outlives the retry means a holder we can't evict --
                    // typically the running game's classloader, which on Windows keeps
                    // the jar open without delete-sharing. Nothing else would ever
                    // retry it: a launch runs no sync. So it is written down for the
                    // next launch to carry out, once that game has let go.
                    failed += PendingVariants.Op.Move(from.fileName.toString(), to.fileName.toString())
                    log.warn("smrt relabel: {} still held after retries; applies at the next launch", mod.filename)
                }
                // Already where the choice wants it, so whatever an earlier attempt
                // left pending about this mod no longer stands.
                !Files.exists(from) -> settled += mod.filename
                // Both names present: the pass that fetched the copy owns that case
                // and has recorded its own leftover.
                else -> Unit
            }
        }
        PendingVariants.update(clientDir, set = failed, cleared = settled)
        return failed.map { it.key }
    }

    /**
     * [relabel] for the resource and shader packs a pack ships: one the player may
     * switch off moved between its name and its `.disabled` one as the choice says,
     * and a required one found off moved back on, no network.
     *
     * A move the game refuses is written down for the next launch, as a mod's is.
     * The game keeps the zip of a selected resource or shader pack open the way it
     * keeps a jar, and on Windows that refuses the rename for as long as it runs.
     */
    override fun relabelAssets(clientDir: Path, assets: List<SmrtAssetEntry>, assetState: Map<String, Boolean>): List<String> {
        val failed = mutableListOf<PendingVariants.Op>()
        val settled = mutableListOf<String>()
        for (asset in assets) {
            if (!asset.hasOffName) continue
            // A required asset is moved back on wherever it is found off, see
            // [SmrtAssetEntry.hasOffName]: nothing else would ever move it.
            val enabled = !asset.toggleable || (assetState[asset.dest] ?: true)
            val active = resolveSafe(clientDir, asset.dest, "asset ${asset.dest}")
            val disabled = resolveSafe(clientDir, OffName.of(asset.dest), "asset ${asset.dest}")
            val from = if (enabled) disabled else active
            val to = if (enabled) active else disabled
            when {
                !Files.exists(from) -> settled += asset.dest
                Files.exists(to) -> Unit
                else -> runCatching { fileOpRetry("smrt relabel ${asset.dest}") { Files.move(from, to, StandardCopyOption.REPLACE_EXISTING) } }
                    .onSuccess { settled += asset.dest }
                    .onFailure {
                        failed += PendingVariants.Op.Move(
                            from.fileName.toString(),
                            to.fileName.toString(),
                            dir = asset.dest.substringBefore('/'),
                        )
                        log.warn("smrt relabel: {} still held after retries; applies at the next launch", asset.dest)
                    }
            }
        }
        PendingVariants.update(clientDir, set = failed, cleared = settled)
        return failed.map { it.key }
    }

    /**
     * Asks a second time for the variants something was holding while the plan was
     * built, and answers with whatever still will not go.
     *
     * Worth asking twice because the two attempts sit either side of the transfers:
     * a game still shutting down, or a scanner reading the jar, has had the length
     * of a download to let go of it. Windows is where this matters, since a running
     * JVM keeps its mod jars open without delete-sharing.
     */
    private fun sweepStale(stale: List<Path>): List<String> {
        val left = mutableListOf<String>()
        for (path in stale) {
            runCatching { fileOpRetry("smrt sync drop stale ${path.fileName}") { Files.deleteIfExists(path) } }
                .onFailure { left += path.fileName.toString() }
        }
        return left
    }

    /**
     * [sweepStale], then the pending record brought in line with this pass: what
     * [placed] names is settled unless its leftover is still here, and a leftover
     * is written down for the next launch to drop.
     */
    private fun settleStuck(clientDir: Path, packId: String, stuck: List<Path>, placed: List<String>) {
        val left = sweepStale(stuck)
        PendingVariants.update(clientDir, set = left.map { PendingVariants.Op.Drop(it) }, cleared = placed)
        reportStuckVariants(packId, left)
    }

    /**
     * Says when a mod the player switched off is still the one on disk under its
     * loadable name.
     *
     * Only the active variant is worth a word. A leftover `.disabled` is a file no
     * loader opens, so it costs disk and nothing else, while an active jar is the
     * mod running in the game after the player asked for it not to. The wording
     * matches the toggle path's, because it is the same promise: the choice is
     * recorded and takes effect once whatever holds the file lets go.
     */
    private fun reportStuckVariants(packId: String, stuck: List<String>) {
        val loadable = stuck.filterNot { OffName.isOff(it) }
        if (loadable.isEmpty()) return
        log.warn(
            "smrt sync: pack={} could not drop {} active variant(s) of switched-off mods: {}",
            packId, loadable.size, loadable,
        )
        ActionRing.record(
            "$packId: ${loadable.size} file(s) held open, the content change applies at the next launch (${loadable.joinToString()})",
        )
    }

    /**
     * [sweepStale] for the assets: the other name of a switchable asset that could
     * not be dropped while the plan was built. Logged and left, see [relabelAssets].
     */
    private fun settleStuckAssets(packId: String, stuck: List<Path>) {
        val left = sweepStale(stuck)
        if (left.isNotEmpty()) log.warn("smrt sync: pack={} could not drop {} stale asset variant(s): {}", packId, left.size, left)
    }

    /**
     * Says, once per pass, what the pack asked for and nobody could supply.
     *
     * The log line is for whoever reads a log. The action ring is the one a player
     * reaches without being told to look: an install that quietly places less than
     * the pack describes ends at a loader or a server refusing it, and neither of
     * those names the mod or says the launcher already knew.
     */
    private fun reportUnfetchable(packId: String, unfetchable: Map<String, String>) {
        if (unfetchable.isEmpty()) return
        log.warn(
            "smrt sync: pack={} placed {} fewer entr(ies) than it names: {}",
            packId, unfetchable.size, unfetchable,
        )
        ActionRing.record(
            "$packId: ${unfetchable.size} file(s) the pack names could not be fetched (${unfetchable.keys.joinToString()})",
        )
    }

    private fun readSourceMarker(marker: Path): String? =
        marker.toFile()
            .takeIf { it.exists() }
            ?.readText()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

    /** Published the same way as the roster: a half-written marker reads as a different source. */
    private fun writeSourceMarker(marker: Path, value: String) {
        runCatching { AtomicFiles.writeString(marker, value) }
            .onFailure { log.warn("smrt sync: failed to write source marker", it) }
    }

    /**
     * Mods land at `mods/{filename}`; an optional mod toggled OFF lands at
     * `mods/{filename}.disabled` (Forge ignores non-`.jar` names), so flipping a
     * toggle is a rename rather than a re-download. When the stale variant
     * already holds the right bytes it is moved into place; otherwise it is
     * removed and the active variant fetched. Forge 1.12.2 scans both `mods/`
     * and `mods/{mcversion}/`, so flat placement still loads.
     */
    private suspend fun planMod(
        mod: SmrtModEntry,
        clientDir: Path,
        enabled: Boolean,
        stuck: MutableList<Path> = mutableListOf(),
    ): Planned = withContext(Dispatchers.IO) {
        val modsDir = clientDir.resolve("mods")
        val activeDest = resolveSafe(modsDir, mod.filename, "mod ${mod.filename}")
        val disabledDest = resolveSafe(modsDir, OffName.of(mod.filename), "mod ${mod.filename}")
        val dest = if (enabled) activeDest else disabledDest
        val stale = if (enabled) disabledDest else activeDest

        if (!isUpToDate(dest, mod.sha1, mod.sizeBytes) && isUpToDate(stale, mod.sha1, mod.sizeBytes)) {
            Files.createDirectories(dest.parent)
            fileOpRetry("smrt sync move ${mod.filename}") { Files.move(stale, dest, StandardCopyOption.REPLACE_EXISTING) }
            return@withContext Planned.UpToDate
        }
        // The variant under the other name cannot be the manifest's bytes: the move
        // above is what claims it when it is. So whatever is left there is stale by
        // definition, whether or not the entry itself can be fetched.
        //
        // The outcome is kept rather than dropped. When this is the ACTIVE jar of a
        // mod the player turned off, a holder that outlives the retry leaves it
        // loading: the new copy is fetched beside it under the disabled name, the
        // relabel step then declines because both names exist, and the roster lists
        // both on purpose, so the sweep will not take either. The toggle silently
        // does not happen. [sweepStale] asks again once the transfers are done.
        runCatching { fileOpRetry("smrt sync drop stale ${mod.filename}") { Files.deleteIfExists(stale) } }
            .onFailure { stuck.add(stale) }
        plan(dest, mod.sha1, mod.sizeBytes, mod.source, "mod ${mod.filename}")
    }

    /**
     * No name-based exemption here, deliberately.
     *
     * The `clients/` path needs one: it downloads whatever the server's manifest
     * lists, with no record of what it put there last time, so without a list of
     * names to leave alone it overwrites a player's own settings. The mirror was
     * built to replace that path and does not have the problem -- it keeps the
     * installed version's manifest as a baseline, so the reconciler can tell a file
     * the pack shipped from one the player wrote, and answers each case on its own.
     *
     * Carrying the list here made the mirror worse rather than safer: a name on it
     * was skipped in BOTH directions, so a pack could not deliver its own
     * `servers.dat` or its JEI settings at all -- the pack ships the server list on
     * purpose, and the exemption silently dropped it.
     */
    private suspend fun planAsset(
        asset: SmrtAssetEntry,
        clientDir: Path,
        enabled: Boolean = true,
        stuck: MutableList<Path> = mutableListOf(),
    ): Planned = withContext(Dispatchers.IO) {
        val active = resolveSafe(clientDir, asset.dest, "asset ${asset.dest}")
        if (!asset.hasOffName) return@withContext plan(active, asset.sha1, asset.sizeBytes, asset.source, "asset ${asset.dest}")
        // An asset that can sit under a `.disabled` name is placed the way [planMod]
        // places a mod: under the name the choice gives it, the bytes moved across
        // when they are already under the other name rather than fetched again, and
        // that other name gone. A required one has no off, so it lands on, which is
        // what moves one switched off before the curator made it required.
        val disabled = resolveSafe(clientDir, OffName.of(asset.dest), "asset ${asset.dest}")
        val dest = if (enabled || !asset.toggleable) active else disabled
        val stale = if (dest == active) disabled else active
        if (!isUpToDate(dest, asset.sha1, asset.sizeBytes) && isUpToDate(stale, asset.sha1, asset.sizeBytes)) {
            Files.createDirectories(dest.parent)
            fileOpRetry("smrt sync move ${asset.dest}") { Files.move(stale, dest, StandardCopyOption.REPLACE_EXISTING) }
            return@withContext Planned.UpToDate
        }
        runCatching { fileOpRetry("smrt sync drop stale ${asset.dest}") { Files.deleteIfExists(stale) } }
            .onFailure { stuck.add(stale) }
        plan(dest, asset.sha1, asset.sizeBytes, asset.source, "asset ${asset.dest}")
    }

    /**
     * Resolves [relative] against [root] and rejects entries that
     * escape the root via `..` segments or absolute paths. A hostile
     * or buggy manifest could otherwise hand the launcher
     * `../../../etc/cron.d/payload` and end up overwriting arbitrary
     * files writable by the launcher process. The mirror is trusted
     * but the boundary check is cheap and means a single bad
     * manifest entry can never escape the per-instance directory.
     *
     * **Threat model**: defends against MANIFEST-DRIVEN traversal
     * (a bad/hostile mirror manifest entry). Does NOT defend against
     * a pre-existing symlink inside `root` that points outside --
     * the lexical [Path.normalize] check is purely string-based, so
     * `<root>/config -> /opt/shared-configs` followed by manifest
     * entry `config/foo.cfg` writes to /opt/shared-configs/foo.cfg
     * even though the lexical check passes. Symlinks under `<root>`
     * are assumed user-installed and trusted; if the threat model
     * ever broadens (multi-tenant installs, sandboxed sync), switch
     * to `toRealPath(NOFOLLOW_LINKS)` per parent component before
     * the startsWith comparison.
     */
    private fun resolveSafe(root: Path, relative: String, label: String): Path =
        resolveWithinRoot(root, relative, label)

    /**
     * What one manifest entry needs: see [Planned] for the three answers and why
     * two of them are not the same one.
     *
     * The up-to-date check happens here rather than being left to the engine
     * because of what sits between: a `modrinth` source needs an API round trip to
     * turn into a URL, and doing that for the ninety-odd mods already on disk would
     * put a hundred needless requests in front of every re-sync.
     */
    private suspend fun plan(
        dest: Path,
        expectedSha1: String,
        expectedSize: Long,
        source: SmrtSource,
        label: String,
    ): Planned {
        // Asked before anything about the source, because the file being right is
        // the end this is all for. An entry nothing here can fetch may still be on
        // disk: the log for one tells the player to install it by hand, and having
        // done so they are owed silence rather than a warning and a repair that
        // reports their pack broken.
        transfers.claimKept(dest, Digest(DigestAlgorithm.SHA1, expectedSha1))
        if (isUpToDate(dest, expectedSha1, expectedSize)) {
            return Planned.UpToDate
        }
        if (source is SmrtSource.Unknown) {
            // Forward-compat: a source type this launcher version does not
            // understand. Skip the entry instead of failing the whole sync.
            log.warn("smrt sync: skipping {} -- unsupported source type; update the launcher to install it", label)
            return Planned.Unfetchable("the launcher does not understand where this is published")
        }
        if (source is SmrtSource.CurseForge && source.url == null) {
            // Named but not served: the project's author has turned off
            // third-party distribution, so the mirror may say whose file this
            // is and may not hand it over. A different thing from a type we do
            // not know, and the log says which so nobody goes looking for a
            // launcher update that would not help.
            log.warn(
                "smrt sync: skipping {} -- its author disallows third-party distribution (curseforge {}/{}), so it has to be installed by hand",
                label, source.projectId, source.fileId,
            )
            return Planned.Unfetchable("its author disallows third-party distribution, so it has to be installed by hand")
        }
        val url = resolveUrl(source)
        // The address is the manifest's to name and the bytes are pinned by sha1, so
        // nothing it points at can install the wrong file. The request itself still
        // happens on its say-so, and in plaintext it tells anyone on the route what
        // the player is installing and can be aimed at whatever answers http on the
        // local network. Over https the far end has to hold a certificate for the
        // name, which nothing on a LAN does.
        if (!isHttps(url)) {
            log.warn("smrt sync: skipping {}, the manifest names a non-https address for it", label)
            return Planned.Unfetchable("the pack names an address that is not https for it")
        }
        log.debug("smrt sync: fetching {} <- {}", label, url)
        return Planned.Fetch(
            Transfer(
                url = url,
                dest = dest,
                expect = Digest(DigestAlgorithm.SHA1, expectedSha1),
                size = expectedSize,
            )
        )
    }

    /**
     * Resolves a [SmrtSource] to an actual download URL. The two
     * mirror-hosted variants carry the URL inline in the manifest;
     * `modrinth` needs a round-trip to Modrinth's API to fetch the
     * version's primary file URL. Picks the file flagged `primary:
     * true`, falling back to `files[0]` only if no entry is marked
     * primary -- Modrinth versions often ship multiple artifacts
     * (sources, deobf, signatures) and the first is not guaranteed
     * to be the installable one.
     */
    private suspend fun resolveUrl(source: SmrtSource): String = when (source) {
        is SmrtSource.SmrtCache  -> source.url
        is SmrtSource.SmrtStatic -> source.url
        // The mirror resolved this at build time, which is why no key is
        // needed here. `plan` has already skipped the entry when it is absent.
        is SmrtSource.CurseForge -> source.url
            ?: error("curseforge ${source.projectId}/${source.fileId} carries no url")
        // A release asset is public, so the mirror hands over a plain link and
        // there is nothing to resolve.
        is SmrtSource.Github     -> source.url
        is SmrtSource.Modrinth   -> {
            val v = modrinth.resolveVersion(source.projectId, source.versionId)
            v.primaryFile().url
        }
        // Unreachable: `plan` answers Unfetchable before resolving a URL.
        // Kept exhaustive so a new SmrtSource variant forces a decision here.
        is SmrtSource.Unknown    -> error("resolveUrl called on an unsupported source")
    }

    private fun isHttps(url: String): Boolean =
        runCatching { URI(url).scheme.equals("https", ignoreCase = true) }.getOrDefault(false)

    /**
     * Up-to-date check: file exists, right size, right sha1. Cheap
     * shortcut to skip downloads on re-sync of the same manifest.
     * Size check first so a totally wrong file fails fast without a
     * full hash walk.
     */
    private fun isUpToDate(dest: Path, expectedSha1: String, expectedSize: Long): Boolean {
        if (!Files.exists(dest) || !Files.isRegularFile(dest)) return false
        if (Files.size(dest) != expectedSize) return false
        return DigestAlgorithm.SHA1.of(dest).equals(expectedSha1, ignoreCase = true)
    }

    companion object {
        /**
         * The wire-format generation this client understands. Mirror
         * may serve a higher schema_version after a wire-incompatible
         * change; this client must refuse rather than misinterpret.
         */
        const val EXPECTED_SCHEMA = 2

        private const val SOURCE_MIRROR = "mirror"
        private const val MODS_PREFIX = "mods/"
    }
}
