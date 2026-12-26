package dev.hivens.launcher.mrpack

import dev.hivens.pack.content.PlayersOwn
import dev.hivens.files.isSameFile
import dev.hivens.launcher.readingArchive
import dev.hivens.packs.api.InstanceFolders
import dev.hivens.pack.content.PackFileRecord
import dev.hivens.pack.content.PackFileEntry
import dev.hivens.pack.content.OffName
import dev.hivens.pack.content.ResourcePackChoice
import dev.hivens.launcher.util.instanceDirName
import dev.hivens.transfer.Digest
import dev.hivens.transfer.DigestAlgorithm
import dev.hivens.transfer.of
import dev.hivens.transfer.SkipIfPresent
import dev.hivens.transfer.Transfer
import dev.hivens.transfer.TransferEngine
import dev.hivens.files.UnpackBudget
import dev.hivens.files.UnpackLimits
import dev.hivens.launch.IJavaManager
import dev.hivens.packs.api.PackRepository
import dev.hivens.packs.api.CachedManifestSnapshot
import dev.hivens.packs.api.InstanceRuntime
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.PackReference
import dev.hivens.launch.runtime.RuntimeProvisioner
import dev.hivens.pack.apply.withBuildOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.time.Instant
import java.util.UUID
import java.util.zip.CRC32
import java.util.zip.ZipFile

/**
 * Installs a Modrinth modpack (`.mrpack`) into a launcher instance -- the
 * file-based sibling of [dev.hivens.launcher.smrt.SmrtSyncService]. Both end at a
 * [PackInstance] that launches through the same runtime resolution.
 *
 * A `.mrpack` is a zip with `modrinth.index.json` (mc + loader dependencies and
 * a list of files to fetch by URL + hash) plus `overrides/` and
 * `client-overrides/` trees copied verbatim into the instance. The loader
 * dependency key is mapped to this project's [dev.hivens.launch.runtime.loader.LoaderRegistry]
 * id and fed to [RuntimeProvisioner.ensureRuntime].
 *
 * Security: every `files[].path` and override entry is resolved under the
 * instance dir and rejected if it escapes (zip-slip / traversal). Downloaded
 * bytes are verified against the strongest hash the index pins (sha512 over
 * sha1); a file entry with downloads but no usable hash is rejected, so a
 * tampered mirror can't substitute content -- not even by omitting sha1. The
 * index itself arrives inside the archive, so a downloaded archive is held to
 * the digest its source publishes before anything in it is believed.
 */
class MrpackInstaller(
    private val transfers: TransferEngine,
    private val json: Json,
    private val javaManager: IJavaManager,
    private val runtimeProvisioner: RuntimeProvisioner,
    private val repository: PackRepository,
    private val dataDir: Path,
) {
    private val log = LoggerFactory.getLogger(MrpackInstaller::class.java)

    /** [title] is what the source calls the pack. The archive's own name is often that of the build, and names a pack that came as a file. */
    suspend fun install(
        mrpack: Path,
        source: MrpackSource? = null,
        title: String? = null,
        iconUrl: String? = null,
        bannerUrl: String? = null,
        onReserveDir: (Path) -> Unit = {},
        progress: (current: Int, total: Int, filename: String) -> Unit = { _, _, _ -> },
    ): PackInstance = withContext(Dispatchers.IO) {
        ZipFile(mrpack.toFile()).use { zip ->
            val index = readIndex(zip)
            val mcVersion = index.dependencies[DEP_MINECRAFT]
                ?: throw IOException("mrpack has no '$DEP_MINECRAFT' dependency")
            val (loaderName, loaderVersion) = resolveLoader(index.dependencies)
            val displayName = title?.ifBlank { null } ?: index.name.ifBlank { "Imported pack" }

            val instanceId = UUID.randomUUID().toString()
            val instanceDirName = instanceDirName(displayName, instanceId)
            val clientDir = InstanceFolders.of(dataDir, instanceDirName)
            // Reserve before createDirectories, so a cancel mid-download can
            // delete exactly this partial dir.
            onReserveDir(clientDir)
            Files.createDirectories(clientDir)
            log.info("mrpack: installing '{}' ({} {} on {}) -> {}", displayName, loaderName ?: "vanilla", loaderVersion, mcVersion, clientDir)

            // 1. Files fetched by URL. Skip anything the pack marks unsupported
            //    on the client; optional client content installs by default
            //    (per-entry opt-out is the optional-mods system's job later).
            val files = index.files.filter { it.env?.client != ENV_UNSUPPORTED }
            transfers.fetchAll(files.map { transferFor(it, clientDir) }) { p ->
                progress(p.filesDone, p.filesTotal, p.current)
            }

            // 2. Verbatim trees. client-overrides wins over overrides on a clash.
            //    Same applier the update uses: against an empty record nothing
            //    counts as unchanged, so every entry is written.
            val overrides = overrideEntries(zip, OVERRIDES) + overrideEntries(zip, CLIENT_OVERRIDES)
            applyOverrides(zip, clientDir, overrides, emptyMap(), budgetFor(mrpack), progress = progress)
            val overrideCrcs = overrides.mapNotNull { (path, e) -> e.crc?.let { path to it } }.toMap()

            // 3. What the pack put here, before anything else can have been here.
            //    An update reads this to tell the pack's own files from the
            //    player's; without it the only safe answer is to reinstall, and
            //    that takes their worlds and configs with it. Written before the
            //    instance is registered, so a crash in between leaves an orphan
            //    directory rather than a registered instance we know nothing about.
            PackFileRecord.write(
                clientDir,
                PackFileRecord.captureAll(
                    clientDir = clientDir,
                    publishedSha1 = files.mapNotNull { f -> f.hashes[HASH_SHA1]?.let { f.path to it } }.toMap(),
                    archiveCrc32 = overrideCrcs,
                ),
            )
            ResourcePackChoice.recordBuild(clientDir, selectionOf(zip, overrides).orEmpty())

            // 4. Canonical runtime into the shared roots (idempotent).
            runtimeProvisioner.ensureRuntime(mcVersion, loaderName, loaderVersion, progress)

            // Provenance: a Modrinth install stamps origin/id/version from [source]
            // so the update flow can find newer versions; a plain local import
            // (source == null) stays Local, and has the instance's own id.
            val pinned = (source?.version ?: index.versionId).ifBlank { null }
            val instance = PackInstance(
                id = instanceId,
                packRef = PackReference(
                    origin = source?.origin ?: PackOrigin.Local,
                    id = source?.id ?: instanceId,
                    version = pinned,
                ),
                displayName = displayName,
                iconUrl = iconUrl,
                bannerUrl = bannerUrl,
                instanceDirName = instanceDirName,
                createdAtEpoch = Instant.now().epochSecond,
                pinnedPackVersion = pinned,
                installedBuildKey = source?.buildKey,
                runtime = InstanceRuntime(),  // heap left to the global adaptive sizer
                cachedManifest = CachedManifestSnapshot(
                    minecraftVersion = mcVersion,
                    loaderName = loaderName ?: "vanilla",
                    loaderVersion = loaderVersion,
                    javaMajor = javaManager.detectJavaVersion(mcVersion),
                    javaDeclared = false,
                ),
            )
            repository.put(instance)
            log.info("mrpack: registered instance {}", instanceId)
            instance
        }
    }

    /**
     * Moves an installed instance to the pack version in [mrpack], touching only
     * what the pack itself owns.
     *
     * Files the previous version shipped and this one does not are removed;
     * files this one changes are written; files it does not change are left
     * exactly as they are, edits included. Anything the player put here is never
     * considered: it is not in the record, so it is not the pack's to move.
     *
     * A conflict -- the player edited a file that this version also changes --
     * resolves to the pack's copy and a line in the log. Deciding it any other
     * way makes the launcher answerable for someone else's pack, and a merge in
     * a directory nobody controls is worse than a plain rule loudly stated.
     *
     * A world that stands and a list of servers the game has written since are the
     * player's, whoever brought them: neither is written nor retired, see [PlayersOwn].
     *
     * The resource packs the player selected in the game's options stay selected,
     * until a version selects other packs than the one before it did: then its
     * selection stands.
     *
     * An instance with no record (installed before records existed) updates as a
     * full write of the pack's content and deletes nothing at all: not knowing
     * what was ours, the safe reading is that none of it was. Onto another loader it
     * is refused before anything is written, since every mod of the old one would
     * stay beside those of the new.
     *
     * [strictMods] holds `mods/` to the version: a file the version ships there is
     * measured against the disk rather than the record and written unless it holds
     * the version's bytes, and one switched off by its name is switched back on.
     * Everything else updates as above. A reattach asks for that: the pack's mods
     * are its source's again, and the record cannot see an edit that kept a jar's
     * size.
     */
    suspend fun update(
        instance: PackInstance,
        mrpack: Path,
        source: MrpackSource? = null,
        /**
         * The archive of the version currently installed, for an instance that
         * predates the record. Its file list stands in for the baseline, which is
         * the only way to know what the pack put here when nothing wrote it down.
         */
        installedArchive: Path? = null,
        progress: (current: Int, total: Int, filename: String) -> Unit = { _, _, _ -> },
        strictMods: Boolean = false,
    ): PackInstance = withContext(Dispatchers.IO) {
        val clientDir = instance.folderIn(dataDir)
        if (!Files.isDirectory(clientDir)) throw IOException("instance dir is gone: $clientDir")

        ZipFile(mrpack.toFile()).use { zip ->
            val index = readIndex(zip)
            val mcVersion = index.dependencies[DEP_MINECRAFT]
                ?: throw IOException("mrpack has no '$DEP_MINECRAFT' dependency")
            val (loaderName, loaderVersion) = resolveLoader(index.dependencies)

            // Without a baseline an update cannot retire what the previous
            // version shipped, and a pack that renames its jars per version, which
            // is every pack, ends up with both copies installed and a
            // game that will not start. Reading the old archive costs one small
            // download and only happens until a record exists.
            val baseline = PackFileRecord.read(clientDir).ifEmpty { null } ?: installedArchive?.let { baselineFrom(it) }
            val loaderBefore = instance.cachedManifest?.loaderName
            if (baseline == null && !strictMods && loaderBefore != null && !loaderBefore.equals(loaderName ?: NO_LOADER, ignoreCase = true)) {
                throw IOException(
                    "cannot move ${instance.instanceDirName} from $loaderBefore to ${loaderName ?: NO_LOADER}: nothing says which mods " +
                        "its pack installed, and they would stay beside the new ones. Reinstall the pack to update it.",
                )
            }
            val old = baseline.orEmpty()

            // Before anything is written into the instance. It fills only the
            // shared roots, so a failure here leaves the instance on the version it
            // was on. Run last, as it was, a failure left the directory on the new
            // version under a record still naming the old Minecraft and loader.
            runtimeProvisioner.ensureRuntime(mcVersion, loaderName, loaderVersion, progress)

            val files = index.files.filter { it.env?.client != ENV_UNSUPPORTED }
            // client-overrides wins on a clash, so it is read second.
            val overrides = overrideEntries(zip, OVERRIDES) + overrideEntries(zip, CLIENT_OVERRIDES)
            val ours = files.map { it.path }.toSet() + overrides.keys
            val theirs = playersOf(clientDir, ours + old.keys, old)

            val selected = selectionOf(zip, overrides)
            val selectedBefore = ResourcePackChoice.ofBuild(clientDir) ?: installedArchive?.let(::selectionOf)

            // A mod the player switched off by its name is the pack's bytes already:
            // put back under its own name rather than fetched again beside it.
            if (strictMods) {
                // A link under a mod's name is not the version's file whatever it
                // points at, and the fetch below checks what is in place through it.
                files.filter { it.path.startsWith(MODS_DIR) }.forEach { file ->
                    val dest = safeResolve(clientDir, file.path)
                    if (Files.isSymbolicLink(dest)) Files.delete(dest)
                }
                files.forEach { file ->
                    val off = switchedBackOn(clientDir, file) ?: return@forEach
                    Files.move(off, safeResolve(clientDir, file.path))
                }
            }
            val wanted = files.filter { file -> file.path !in theirs && fetches(clientDir, file, old, strictMods) }
            log.info(
                "mrpack update: {} of {} indexed file(s) need fetching for {}",
                wanted.size, files.size, instance.instanceDirName,
            )
            if (wanted.isNotEmpty()) {
                transfers.fetchAll(wanted.map { transferFor(it, clientDir) }) { p ->
                    progress(p.filesDone, p.filesTotal, p.current)
                }
            }

            applyOverrides(zip, clientDir, overrides.filterKeys { it !in theirs }, old, budgetFor(mrpack), strictMods, selectedBefore, progress)

            // Retiring last, not first. A file this version drops is one the old
            // version was still using, so removing it before the replacements are
            // down means a failed download leaves an instance that is neither
            // version. The launcher that defines the format deletes first and has
            // no filesystem rollback, and an interrupted update there empties the
            // instance.
            retire(clientDir, retiredBy(old.keys, ours) - theirs, ours)

            val pinned = (source?.version ?: index.versionId).ifBlank { null }
            val updated = instance.copy(
                packRef = instance.packRef.copy(version = pinned ?: instance.packRef.version),
                pinnedPackVersion = pinned,
                installedBuildKey = source?.buildKey ?: instance.installedBuildKey,
                cachedManifest = CachedManifestSnapshot(
                    minecraftVersion = mcVersion,
                    loaderName = loaderName ?: "vanilla",
                    loaderVersion = loaderVersion,
                    javaMajor = javaManager.detectJavaVersion(mcVersion),
                    javaDeclared = false,
                ),
            )

            PackFileRecord.write(
                clientDir,
                PackFileRecord.captureOf(
                    clientDir = clientDir,
                    // What is the player's is not recorded as placed, or the next version would find it untouched.
                    paths = ours - theirs,
                    publishedSha1 = files.mapNotNull { f -> f.hashes[HASH_SHA1]?.let { f.path to it } }.toMap(),
                    archiveCrc32 = overrides.mapNotNull { (path, e) -> e.crc?.let { path to it } }.toMap(),
                ),
            )
            ResourcePackChoice.recordBuild(clientDir, selected.orEmpty())
            // The build fields onto the record as it is now: the update took minutes,
            // and what was written meanwhile (playtime as a game runs) is not ours.
            val written = repository.update(instance.id) { it.withBuildOf(updated) } ?: updated
            log.info("mrpack update: {} now at {}", instance.instanceDirName, pinned ?: "an unnamed version")
            written
        }
    }

    /**
     * What a version of this pack ships, read out of its archive.
     *
     * Deliberately not the same thing as a record: it describes the pack, not
     * what is on anyone's disk, so the hashes are the ones the index publishes
     * and the sizes and times are unknown. That is enough for the only question
     * asked of a baseline -- which paths were the pack's -- and enough for the
     * hash comparison that decides whether a file needs fetching again. Null where the archive could not be read.
     */
    private fun baselineFrom(archive: Path): Map<String, PackFileEntry>? = runCatching {
        ZipFile(archive.toFile()).use { zip ->
            if (zip.getEntry(INDEX_NAME) == null) return@use null
            val index = readIndex(zip)
            val out = HashMap<String, PackFileEntry>()
            index.files.filter { it.env?.client != ENV_UNSUPPORTED }.forEach { file ->
                out[file.path] = PackFileEntry(file.hashes[HASH_SHA1].orEmpty(), file.fileSize, 0L, null)
            }
            (overrideEntries(zip, OVERRIDES) + overrideEntries(zip, CLIENT_OVERRIDES)).forEach { (path, entry) ->
                out[path] = PackFileEntry("", 0L, 0L, entry.crc)
            }
            log.info("mrpack update: baseline of {} file(s) read from the installed version's archive", out.size)
            out
        }
    }.getOrElse {
        log.warn("mrpack update: could not read the installed version's archive; nothing will be retired", it)
        null
    }

    /**
     * Every path a version of the pack places into an instance, read out of its
     * archive: the index's client files and both override trees.
     *
     * What an update of this version can create or replace, which is what a
     * snapshot taken before it has to hold and what a rollback may remove.
     */
    fun archivePaths(archive: Path): Set<String> = ZipFile(archive.toFile()).use { zip ->
        val index = readIndex(zip)
        index.files.filter { it.env?.client != ENV_UNSUPPORTED }.map { it.path }.toSet() +
            overrideEntries(zip, OVERRIDES).keys + overrideEntries(zip, CLIENT_OVERRIDES).keys
    }

    private fun readIndex(zip: ZipFile): MrpackIndex {
        val indexEntry = zip.getEntry(INDEX_NAME)
            ?: throw IOException("not a .mrpack: no $INDEX_NAME at the archive root")
        return json.decodeFromString(
            MrpackIndex.serializer(),
            readingArchive(zip.name) { zip.getInputStream(indexEntry).readBytes() }.decodeToString(),
        )
    }

    /** An override entry as the archive holds it: where it lands, and its recorded CRC. */
    private data class OverrideEntry(val name: String, val crc: Long?)

    private fun overrideEntries(zip: ZipFile, prefix: String): Map<String, OverrideEntry> {
        val out = HashMap<String, OverrideEntry>()
        val entries = zip.entries()
        while (entries.hasMoreElements()) {
            val entry = entries.nextElement()
            if (entry.isDirectory || !entry.name.startsWith(prefix)) continue
            val relative = entry.name.removePrefix(prefix)
            if (relative.isEmpty()) continue
            out[relative] = OverrideEntry(entry.name, entry.crc.takeIf { it >= 0 })
        }
        return out
    }

    /**
     * Writes the overrides this version changed, and only those.
     *
     * An entry whose CRC matches the record is one the pack has not touched
     * since we placed it, so it is left alone -- which is also what preserves an
     * edit the player made to a config this version does not care about.
     *
     * [strictMods] holds an override under `mods/` to the disk instead, see [update].
     * [selectedBefore] is what the version before selects in the game's options, see
     * [ResourcePackChoice.merge].
     *
     * [progress] counts them as a step of its own. An exported pack carries tens of
     * thousands, and a cancel stops between two of them.
     */
    private suspend fun applyOverrides(
        zip: ZipFile,
        clientDir: Path,
        overrides: Map<String, OverrideEntry>,
        old: Map<String, PackFileEntry>,
        budget: UnpackBudget,
        strictMods: Boolean = false,
        selectedBefore: List<String>? = null,
        progress: (current: Int, total: Int, filename: String) -> Unit = { _, _, _ -> },
    ) {
        var written = 0
        var looked = 0
        for ((relative, entry) in overrides) {
            currentCoroutineContext().ensureActive()
            progress(looked++, overrides.size, relative)
            val dest = safeResolve(clientDir, relative)
            val rec = old[relative]
            if (!writes(zip, clientDir, relative, entry, old, strictMods)) continue

            if (rec != null && Files.isRegularFile(dest) && touchedSince(dest, rec)) {
                log.warn(
                    "mrpack update: overwriting '{}', which was edited after install and this version changes too",
                    relative,
                )
            }
            Files.createDirectories(dest.parent)
            budget.entry()
            // Beside the destination and moved over it, never written into it. A
            // pre-update snapshot holds the old file by a hardlink, and a write into
            // the same inode rewrites the snapshot's copy with it, so a rollback put
            // back the very bytes it was meant to undo.
            val staged = dest.resolveSibling("${dest.fileName}$STAGING_SUFFIX")
            try {
                readingArchive(entry.name) { zip.getInputStream(zip.getEntry(entry.name)).use { input -> budget.copyTo(input, staged) } }
                if (relative == ResourcePackChoice.OPTIONS && Files.isRegularFile(dest)) {
                    Files.write(staged, ResourcePackChoice.merge(Files.readAllBytes(dest), Files.readAllBytes(staged), selectedBefore, othersArePlayers = false))
                }
                moveAtomic(staged, dest)
            } catch (e: Throwable) {
                val _ = runCatching { Files.deleteIfExists(staged) }
                throw e
            }
            written++
        }
        log.info("mrpack: wrote {} of {} override(s)", written, overrides.size)
    }

    private fun budgetFor(archive: Path): UnpackBudget =
        UnpackBudget(UnpackLimits.packContent(Files.size(archive)), "mrpack overrides")

    /**
     * Whether [update] fetches [file]: under [strictMods] a mod is fetched unless
     * the disk holds its bytes, and otherwise a file is fetched unless the record
     * says the version kept it and it is still as it was placed.
     */
    private fun fetches(clientDir: Path, file: MrpackFile, old: Map<String, PackFileEntry>, strictMods: Boolean): Boolean {
        if (strictMods && file.path.startsWith(MODS_DIR)) return stateOf(clientDir, file) != OnDisk.Same
        val rec = old[file.path] ?: return true
        val dest = safeResolve(clientDir, file.path)
        // The pack did not move it and it is still here as we left it.
        return !(rec.sha1 == file.hashes[HASH_SHA1] && Files.isRegularFile(dest) && Files.size(dest) == rec.size)
    }

    /**
     * Whether [applyOverrides] writes the override at [relative]: under [strictMods]
     * one in `mods/` is written unless the disk holds its bytes, and otherwise one
     * whose CRC matches the record is left alone, edits included.
     */
    private fun writes(
        zip: ZipFile,
        clientDir: Path,
        relative: String,
        entry: OverrideEntry,
        old: Map<String, PackFileEntry>,
        strictMods: Boolean,
    ): Boolean {
        if (strictMods && relative.startsWith(MODS_DIR)) return stateOf(zip, clientDir, relative, entry) != OnDisk.Same
        val rec = old[relative]
        val packKeptIt = rec?.crc32 != null && entry.crc != null && rec.crc32 == entry.crc
        return !(packKeptIt && Files.isRegularFile(safeResolve(clientDir, relative)))
    }

    /**
     * What an [update] of the instance in [clientDir] to the version in [archive],
     * with `strictMods`, would change: the files it writes that the disk does not
     * already hold, the mods it switches back on, and what it retires. Reads the
     * archive and the disk and touches neither.
     *
     * Answered by the same tests that update applies, so what it lists is what
     * that update does, and a file it would leave alone is not listed.
     */
    fun divergence(archive: Path, clientDir: Path): MrpackDivergence = ZipFile(archive.toFile()).use { zip ->
        val index = readIndex(zip)
        val files = index.files.filter { it.env?.client != ENV_UNSUPPORTED }
        val overrides = overrideEntries(zip, OVERRIDES) + overrideEntries(zip, CLIENT_OVERRIDES)
        val old = PackFileRecord.read(clientDir)
        val missing = ArrayList<String>()
        val changed = ArrayList<String>()
        val turnedOn = ArrayList<String>()
        val ours = files.map { it.path }.toSet() + overrides.keys
        val theirs = playersOf(clientDir, ours + old.keys, old)
        fun sort(path: String, state: OnDisk) {
            when (state) {
                OnDisk.Missing -> missing += path
                OnDisk.Changed -> changed += path
                OnDisk.Same -> Unit
            }
        }
        // client-overrides wins on a clash, so an override path is judged once,
        // against the entry that would be written, as [update] writes it.
        files.filter { it.path !in overrides && it.path !in theirs }.forEach { file ->
            when {
                file.path.startsWith(MODS_DIR) && Files.isSymbolicLink(safeResolve(clientDir, file.path)) -> changed += file.path
                switchedBackOn(clientDir, file) != null -> turnedOn += file.path
                fetches(clientDir, file, old, strictMods = true) -> sort(file.path, stateOf(clientDir, file))
            }
        }
        overrides.forEach { (path, entry) ->
            if (path !in theirs && writes(zip, clientDir, path, entry, old, strictMods = true)) sort(path, stateOf(zip, clientDir, path, entry))
        }
        val retired = (retiredBy(old.keys, ours) - theirs).filter { relative ->
            runCatching { Files.isRegularFile(safeResolve(clientDir, relative)) }.getOrDefault(false)
        }
        val mods = LinkedHashMap<String, String>()
        files.forEach { file -> topLevelMod(file.path)?.let { mods[it] = file.hashes[HASH_SHA1].orEmpty() } }
        overrides.keys.forEach { path -> topLevelMod(path)?.let { mods.putIfAbsent(it, "") } }
        val modPaths = ours.filter { it.startsWith(MODS_DIR) }.toSet()
        MrpackDivergence(missing.sorted(), changed.sorted(), retired.sorted(), mods, turnedOn.sorted(), modPaths)
    }

    /**
     * The `.disabled` copy of the mod [file] when the mod is missing under its own
     * name and that copy holds the bytes the index names: a mod the player switched
     * off by renaming it, which a strict update switches back on by renaming it again.
     */
    private fun switchedBackOn(clientDir: Path, file: MrpackFile): Path? {
        if (!file.path.startsWith(MODS_DIR) || stateOf(clientDir, file) != OnDisk.Missing) return null
        val off = safeResolve(clientDir, OffName.of(file.path))
        if (!Files.isRegularFile(off)) return null
        val sha1 = file.hashes[HASH_SHA1]
        val sha512 = file.hashes[HASH_SHA512]
        val same = when {
            sha1 != null -> DigestAlgorithm.SHA1.of(off).equals(sha1, ignoreCase = true)
            sha512 != null -> DigestAlgorithm.SHA512.of(off).equals(sha512, ignoreCase = true)
            else -> false
        }
        return off.takeIf { same }
    }

    /** The resource packs the version in [zip] selects in the game's options, or null where it leaves them be. */
    private fun selectionOf(zip: ZipFile, overrides: Map<String, OverrideEntry>): List<String>? {
        val entry = overrides[ResourcePackChoice.OPTIONS] ?: return null
        return ResourcePackChoice.selectedIn(readingArchive(entry.name) { zip.getInputStream(zip.getEntry(entry.name)).use { it.readBytes() } })
    }

    private fun selectionOf(archive: Path): List<String>? = runCatching {
        ZipFile(archive.toFile()).use { zip -> selectionOf(zip, overrideEntries(zip, OVERRIDES) + overrideEntries(zip, CLIENT_OVERRIDES)).orEmpty() }
    }.getOrNull()

    /** The file name of [path] when it sits directly in `mods/`, where the loader reads it. */
    private fun topLevelMod(path: String): String? =
        path.removePrefix(MODS_DIR).takeIf { path.startsWith(MODS_DIR) && it.isNotEmpty() && '/' !in it }

    /** What the disk holds where an indexed file belongs, measured by the strongest hash the index names. */
    private fun stateOf(clientDir: Path, file: MrpackFile): OnDisk {
        val dest = safeResolve(clientDir, file.path)
        if (!Files.isRegularFile(dest)) return OnDisk.Missing
        val sha1 = file.hashes[HASH_SHA1]
        val sha512 = file.hashes[HASH_SHA512]
        val same = when {
            sha1 != null -> DigestAlgorithm.SHA1.of(dest).equals(sha1, ignoreCase = true)
            sha512 != null -> DigestAlgorithm.SHA512.of(dest).equals(sha512, ignoreCase = true)
            else -> false
        }
        return if (same) OnDisk.Same else OnDisk.Changed
    }

    /** What the disk holds where an override belongs, by CRC32 against the archive's entry. */
    private fun stateOf(zip: ZipFile, clientDir: Path, relative: String, entry: OverrideEntry): OnDisk {
        val dest = safeResolve(clientDir, relative)
        if (!Files.isRegularFile(dest)) return OnDisk.Missing
        val want = entry.crc ?: zip.getInputStream(zip.getEntry(entry.name)).use(::crc32Of)
        val have = Files.newInputStream(dest).use(::crc32Of)
        return if (want == have) OnDisk.Same else OnDisk.Changed
    }

    private fun crc32Of(input: InputStream): Long {
        val crc = CRC32()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n <= 0) break
            crc.update(buffer, 0, n)
        }
        return crc.value
    }

    /** How a file the pack ships compares with what sits in its place. */
    private enum class OnDisk { Missing, Changed, Same }

    /** Cheap edit check: the record's size and mtime, no bytes read. */
    private fun touchedSince(file: Path, rec: PackFileEntry): Boolean = runCatching {
        Files.size(file) != rec.size || Files.getLastModifiedTime(file).toMillis() != rec.mtimeMs
    }.getOrDefault(false)

    /**
     * What a version that places [ours] retires of what the one before placed. Never the game's options: from the first
     * start on they are the player's, whoever shipped the file.
     */
    private fun retiredBy(placed: Set<String>, ours: Set<String>): Set<String> = placed - ours - ResourcePackChoice.OPTIONS

    /** Those of [paths] in [clientDir] that are the player's by now, see [PlayersOwn]. [old] is what the version before placed. */
    private fun playersOf(clientDir: Path, paths: Set<String>, old: Map<String, PackFileEntry>): Set<String> {
        val worlds = PlayersOwn.worldsIn(clientDir, paths)
        val servers = safeResolve(clientDir, PlayersOwn.SERVERS)
        val keepsServers = Files.isRegularFile(servers) && old[PlayersOwn.SERVERS]?.let { !touchedSince(servers, it) } != true
        return paths.filterTo(HashSet()) { PlayersOwn.worldOf(it) in worlds || (keepsServers && it == PlayersOwn.SERVERS) }
    }

    /** Drops files this version no longer ships, and any directory they emptied. One that [ours] names in other letters may be the very file it placed. */
    private fun retire(clientDir: Path, gone: Set<String>, ours: Set<String>) {
        if (gone.isEmpty()) return
        val placed = ours.associateBy { it.lowercase() }
        var removed = 0
        for (relative in gone) {
            val target = runCatching { safeResolve(clientDir, relative) }.getOrElse { continue }
            if (placed[relative.lowercase()]?.let { isSameFile(target, safeResolve(clientDir, it)) } == true) continue
            runCatching { if (Files.deleteIfExists(target)) removed++ }
                .onFailure { log.warn("mrpack update: could not retire {}", relative, it) }
            // Only ever succeeds on a directory nothing else is using, so a
            // folder the player has put something in is safe by construction.
            var parent = target.parent
            while (parent != null && parent.startsWith(clientDir) && parent != clientDir) {
                if (runCatching { Files.deleteIfExists(parent) }.getOrDefault(false)) parent = parent.parent else break
            }
        }
        log.info("mrpack update: retired {} file(s) the new version no longer ships", removed)
    }

    /**
     * Download a `.mrpack` from [url], install it, then drop the archive. [source]
     * stamps the instance's origin/id/version so the update flow can find newer
     * versions later -- this is the Modrinth catalogue install path.
     *
     * [sha1] is required: the index that pins every other file is inside this
     * archive, so an archive taken on trust would let whoever served it choose
     * both the files and the hashes they are checked against.
     */
    suspend fun installFromUrl(
        url: String,
        sha1: String,
        size: Long = -1L,
        source: MrpackSource,
        title: String? = null,
        iconUrl: String? = null,
        bannerUrl: String? = null,
        onReserveDir: (Path) -> Unit = {},
        progress: (current: Int, total: Int, filename: String) -> Unit = { _, _, _ -> },
    ): PackInstance = withContext(Dispatchers.IO) {
        // Named after the pack rather than a fresh temp file per attempt, and inside
        // the data dir: a pack archive runs to hundreds of megabytes, and a partial
        // that a relaunch cannot find is a download that starts over.
        val archive = dataDir.resolve(DOWNLOADS_DIR).resolve(sanitize("${source.id}-${source.version ?: "latest"}") + ".mrpack")
        // By digest: a verified archive left by an attempt that failed later is the
        // right bytes, and anything else at that path is fetched again.
        transfers.fetch(
            Transfer(url = url, dest = archive, expect = Digest(DigestAlgorithm.SHA1, sha1), size = size, skip = SkipIfPresent.ByDigest),
        )
        val instance = install(archive, source, title, iconUrl, bannerUrl, onReserveDir, progress)
        // Dropped only once the install is through. A failure leaves the archive for
        // the next attempt to continue from instead of pulling it again.
        val _ = runCatching { Files.deleteIfExists(archive) }
        instance
    }

    /**
     * Maps the index `dependencies` to (loader id, version). Beside the game the format names the loader there, by a
     * name of its own (`fabric-loader`), and which loader that is is asked of the ones brought in. One nobody brought keeps
     * the name the index gives it, so the runtime refuses the pack by that name rather than start it as vanilla.
     * Returns (null, "") for a vanilla pack (no loader dep).
     */
    internal fun resolveLoader(dependencies: Map<String, String>): Pair<String?, String> {
        val named = dependencies.filterKeys { it != DEP_MINECRAFT }
        for ((key, version) in named) runtimeProvisioner.loaders.called(key)?.let { return it.loader to version }
        return named.entries.firstOrNull()?.toPair() ?: (null to "")
    }

    /**
     * The transfer for one index entry, pinned to the strongest hash the index
     * carries.
     *
     * An entry with downloads but NO usable hash is rejected outright rather than
     * fetched unverified: a hostile index can simply omit sha1, so treating a
     * missing hash as "skip the check" is a content-substitution hole.
     *
     * Every url the entry lists is kept as a mirror, in the index's own order. The
     * format asks for https, and an address of any other kind is none: a pack made to
     * would have the launcher ask whatever answers on the person's own network.
     */
    private fun transferFor(file: MrpackFile, clientDir: Path): Transfer {
        val dest = safeResolve(clientDir, file.path)
        val downloads = file.downloads.filter { it.startsWith("https://", ignoreCase = true) }
        if (downloads.isEmpty()) throw IOException("mrpack file ${file.path} has no https download URL")
        val expect = file.hashes[HASH_SHA512]?.let { Digest(DigestAlgorithm.SHA512, it) }
            ?: file.hashes[HASH_SHA1]?.let { Digest(DigestAlgorithm.SHA1, it) }
            ?: throw IOException("mrpack file ${file.path} pins no sha1/sha512; refusing unverifiable download")
        return Transfer(
            url = downloads.first(),
            dest = dest,
            expect = expect,
            size = file.fileSize,
            mirrors = downloads.drop(1),
        )
    }

    /** Resolves [relative] under [base], rejecting traversal that escapes it. */
    internal fun safeResolve(base: Path, relative: String): Path {
        val root = base.normalize()
        val resolved = root.resolve(relative).normalize()
        if (!resolved.startsWith(root)) {
            throw SecurityException("mrpack entry escapes the instance dir: $relative")
        }
        return resolved
    }

    private fun sanitize(raw: String): String =
        raw.replace(Regex("[^A-Za-z0-9._-]"), "_").take(96)

    private fun moveAtomic(tmp: Path, dest: Path) {
        try {
            Files.move(tmp, dest, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
            Files.move(tmp, dest, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private companion object {
        const val INDEX_NAME = "modrinth.index.json"
        const val OVERRIDES = "overrides/"
        const val CLIENT_OVERRIDES = "client-overrides/"
        const val DEP_MINECRAFT = "minecraft"
        const val ENV_UNSUPPORTED = "unsupported"
        const val HASH_SHA1 = "sha1"
        const val HASH_SHA512 = "sha512"
        const val DOWNLOADS_DIR = "downloads"
        const val STAGING_SUFFIX = ".nexira-staged"
        const val MODS_DIR = "mods/"
        const val NO_LOADER = "vanilla"
    }
}

/**
 * Where an instance stands against one version of its pack, as
 * [MrpackInstaller.divergence] reads it. Paths are relative to the instance.
 */
data class MrpackDivergence(
    /** Files the update writes that are not on disk. */
    val missing: List<String>,
    /** Files the update writes over other bytes on disk. */
    val changed: List<String>,
    /** Files the record says the pack placed, which this version no longer ships, still on disk. */
    val retired: List<String>,
    /** Each name the version places directly in `mods/`, with its sha1 where the index publishes one. */
    val mods: Map<String, String>,
    /** Files the version ships that sit under their `.disabled` name with the right bytes, which it switches back on. */
    val turnedOn: List<String> = emptyList(),
    /** Every path the version places under `mods/`, versioned folders included. */
    val modPaths: Set<String> = emptySet(),
)

/**
 * Provenance for an installed `.mrpack`: the [PackOrigin] plus a source-local id
 * and version stamped onto the resulting instance. Passed for a Modrinth install
 * (origin Modrinth, id = project id); a plain local import omits it and stays
 * Local under the instance's own id.
 */
data class MrpackSource(
    val origin: PackOrigin,
    val id: String,
    val version: String?,
    /**
     * How the source identifies this build, where its version label does not.
     * Recorded onto the instance so "which build is this" survives a source that
     * publishes several under one number.
     */
    val buildKey: String? = null,
)

/** The launch-relevant subset of a `.mrpack` `modrinth.index.json`. */
@Serializable
data class MrpackIndex(
    val formatVersion: Int = 1,
    val game: String = "minecraft",
    val versionId: String = "",
    val name: String = "",
    val summary: String = "",
    val files: List<MrpackFile> = emptyList(),
    val dependencies: Map<String, String> = emptyMap(),
)

@Serializable
data class MrpackFile(
    val path: String,
    val hashes: Map<String, String> = emptyMap(),
    val env: MrpackEnv? = null,
    val downloads: List<String> = emptyList(),
    val fileSize: Long = 0,
)

@Serializable
data class MrpackEnv(
    val client: String = "required",
    val server: String = "required",
)
