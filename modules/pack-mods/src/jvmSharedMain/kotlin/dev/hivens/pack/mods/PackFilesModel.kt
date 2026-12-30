package dev.hivens.pack.mods

import kotlinx.coroutines.SupervisorJob
import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.catalogue.api.ProjectDetails
import dev.hivens.catalogue.api.ProjectIcons
import dev.hivens.catalogue.api.ProjectKind
import dev.hivens.catalogue.api.ProjectListing
import dev.hivens.filepicker.api.PickedCopies
import dev.hivens.filepicker.api.PickedFile
import dev.hivens.launch.api.loader.LoaderMods
import dev.hivens.manifest.flatten
import dev.hivens.pack.content.ContentFolderWatch
import dev.hivens.pack.content.ContentKind
import dev.hivens.pack.content.ContentRef
import dev.hivens.pack.content.InstanceContentManager
import dev.hivens.pack.content.OffPacks
import dev.hivens.pack.content.PackFileRecord
import dev.hivens.pack.mods.api.FileBuilds
import dev.hivens.pack.mods.api.FileOwner
import dev.hivens.pack.mods.api.FilePicture
import dev.hivens.pack.mods.api.FileRef
import dev.hivens.pack.mods.api.FileUpdate
import dev.hivens.pack.mods.api.FileWarning
import dev.hivens.pack.mods.api.OptionalChoices
import dev.hivens.pack.mods.api.PackFile
import dev.hivens.pack.mods.api.PackFilesView
import dev.hivens.pack.scan.DependencyIssue
import dev.hivens.pack.scan.InstalledContent
import dev.hivens.pack.scan.InstanceContentScanner
import dev.hivens.pack.scan.dependencyIssues
import dev.hivens.pack.scan.pathIn
import dev.hivens.packs.api.BuildContents
import dev.hivens.packs.api.BuildEntry
import dev.hivens.packs.api.EntryProblem
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.RunningPackSource
import dev.hivens.packs.api.SourcePackWork
import dev.hivens.packs.api.problems
import dev.hivens.packs.api.switched
import dev.hivens.packs.api.switches
import dev.hivens.packs.api.toggles
import dev.hivens.transfer.DigestAlgorithm
import dev.hivens.transfer.of
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.nio.file.Path
import kotlin.time.Duration.Companion.milliseconds

/** What a [PackFilesModel] works with, one for all of them. */
internal class PackFilesTools(
    val dataDir: Path,
    val scanner: InstanceContentScanner,
    val manager: InstanceContentManager,
    val updater: InstanceContentUpdater,
    val optional: OptionalChoices,
    val running: RunningPackSource,
    /** What the source of a pack does to its packs, asked each time, since a source can be switched on meanwhile. */
    val workOf: (PackInstance) -> SourcePackWork?,
    /** The pictures of files whose archive has none. Null where there is no catalogue. */
    val icons: () -> ProjectIcons?,
    /** Where a file of a kind is looked up and updated from, null where no source of projects is brought in. */
    val projectsOf: (ContentKind) -> ProjectListing?,
    /** What a loader makes of mods on a Minecraft version. */
    val modsOf: (loader: String?, mcVersion: String) -> LoaderMods,
    val pictures: FilePictures = FilePictures(),
    val watch: ContentFolderWatch = ContentFolderWatch(),
) {
    /** Where a picked file with no path is copied before it is added. */
    val copies: PickedCopies = PickedCopies.scratch(dataDir)
}

/**
 * What stands in one pack, whose it is, what is newer and what may be done to it, told as [PackFilesView].
 *
 * The folders are read and watched and the sources asked only while somebody shows the pack. What the disk was told to do
 * is the app's and runs to its end: a delete of forty mods that stopped with the screen left some of them. A rescan
 * follows every change from in here.
 *
 * Every field is read and written on [serial], one step at a time.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class PackFilesModel(
    initial: PackInstance,
    private val tools: PackFilesTools,
    app: CoroutineScope,
    private val publish: (PackFilesView) -> Unit,
) {
    private val serial = Dispatchers.Default.limitedParallelism(1)
    private val life = SupervisorJob(app.coroutineContext[Job])
    private val scope = CoroutineScope(app.coroutineContext + life + serial)

    /** The record is rewritten under this: a build applied, an optional flipped elsewhere, a detach. Followed, not kept. */
    private var pack = initial
    private var work = tools.workOf(initial)

    private var items: List<InstalledContent>? = null

    /** What the pack placed, as row keys, or null where the pack keeps no record of it. */
    private var placed: Set<String>? = null

    /** What the installed build contains, where its source says it, and the build it was read for. */
    private var contents: BuildContents? = null
    private var contentsOf: String? = null

    /** Which of the build's files are on as the person has them, by path. */
    private var switches: Map<String, Boolean> = emptyMap()

    /** The files whose last switch could not be written, by path. */
    private var unswitched: Set<String> = emptySet()

    private var updates: Map<ContentRef, ModUpdate> = emptyMap()
    private var behind: Map<ContentRef, InstanceContentUpdater.PinBehind> = emptyMap()
    private var checkFailed = false
    private var needs: Map<ContentRef, List<DependencyIssue>> = emptyMap()
    private var builds: FileBuilds? = null

    /** The project a file is of and the build it is, by row key. A null project is a file no source knows. */
    private val projects = HashMap<String, ProjectDetails?>()
    private val installed = HashMap<String, ProjectBuild>()

    private val viewers = HashSet<String>()
    private var shown: Job? = null
    private var iconJob: Job? = null
    private var nameJob: Job? = null
    private var checkJob: Job? = null
    private var buildsJob: Job? = null

    /** Told of every change, and drawn once for many: three hundred pictures land one by one. */
    private val changed = Channel<Unit>(Channel.CONFLATED)

    init {
        scope.launch {
            for (change in changed) {
                publish(view())
                delay(TOGETHER)
            }
        }
        changed()
    }

    private fun changed() {
        val _ = changed.trySend(Unit)
    }

    private val folder: Path get() = pack.folderIn(tools.dataDir)
    private val isLocal: Boolean get() = pack.packRef.origin == PackOrigin.Local
    private val keepsMods: Boolean get() = !isLocal && work?.keepsModsToTheBuild == true
    private val mcVersion: String get() = pack.cachedManifest?.minecraftVersion.orEmpty()
    private val loader: LoaderMods get() = tools.modsOf(pack.cachedManifest?.loaderName, mcVersion)

    /** For a pack that is gone. */
    fun close() = life.cancel()

    // ── Shown ───────────────────────────────────────────────────────────

    fun show(viewer: String) = act {
        if (!viewers.add(viewer) || viewers.size > 1) return@act
        shown = scope.launch {
            launch { readContents() }
            rescan()
            if (tools.running.runningPackInstanceId.value != pack.id) {
                // What an earlier launcher left switched off. Not under the game, which holds the packs it has selected.
                val back = withContext(NonCancellable + Dispatchers.IO) { OffPacks.putBackIfFree(folder) }
                if (back.isNotEmpty()) rescan()
            }
            check(force = false)
            tools.watch.changes(folder).collect { rescan() }
        }
    }

    fun hide(viewer: String) = act {
        if (!viewers.remove(viewer) || viewers.isNotEmpty()) return@act
        listOf(shown, iconJob, nameJob, checkJob, buildsJob).forEach { it?.cancel() }
        builds = null
        changed()
    }

    /**
     * Takes a rewritten record. A new build means other contents, asked of what is loaded and not of the record this
     * replaces: a read cut short by the next write would otherwise leave the rows on the build before.
     */
    fun follow(record: PackInstance) = act {
        if (record == pack) return@act
        pack = record
        work = tools.workOf(record)
        val read = contents
        if (read != null && contentsOf == record.installedVersion) switches = read.switches(record.optionalContent) else if (viewers.isNotEmpty()) readContents()
        changed()
    }

    private fun act(block: suspend () -> Unit) {
        val _ = scope.launch { block() }
    }

    // ── Read ────────────────────────────────────────────────────────────

    private suspend fun readContents() {
        val at = pack
        work = tools.workOf(at)
        val reader = work?.contents
        val read = if (reader == null) null else try {
            withContext(Dispatchers.IO) { reader.read(at.packRef.id, at.installedVersion) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.debug("what the build of {} contains could not be read: {}", at.displayName, e.message)
            null
        }
        contents = read
        contentsOf = if (read != null) at.installedVersion else null
        if (read != null) switches = read.switches(pack.optionalContent)
        changed()
    }

    private suspend fun rescan() {
        val dir = folder
        // The record beside the scan: an update rewrites both, and rows were sorted by the build that was replaced.
        val (scanned, record) = withContext(Dispatchers.IO) { tools.scanner.scan(dir) to placedKeysFrom(PackFileRecord.placedIn(dir)) }
        items = scanned
        placed = record
        val mods = loader
        needs = dependencyIssues(scanned, mods.manifests, mods.satisfies)
        changed()
        if (viewers.isNotEmpty()) {
            findPictures(scanned)
            findNames(scanned)
        }
    }

    /**
     * The archive's own picture first, then its project's, then a look through the archive. Only answers are kept: one
     * that could not be asked for is asked again after the next scan.
     */
    private fun findPictures(files: List<InstalledContent>) {
        iconJob?.cancel()
        val dir = folder
        val icons = tools.icons()
        iconJob = scope.launch {
            val gate = Semaphore(PICTURES_AT_ONCE)
            for (file in files) {
                val key = pictureKey(dir, file)
                if (tools.pictures[key] != null) continue
                launch(Dispatchers.IO) {
                    val found = gate.withPermit {
                        val embedded = file.iconBytes
                        val path = file.pathIn(dir)
                        val probed = { tools.scanner.probeJarIcon(path)?.let { FilePicture.Bytes(it) } }
                        if (embedded != null) FilePicture.Bytes(embedded) else try {
                            icons?.of(path, file.kind.toProjectKind().projectType)?.let { FilePicture.Address(it) } ?: probed() ?: FilePicture.None
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            probed()
                        }
                    } ?: return@launch
                    tools.pictures[key] = found
                    changed()
                }
            }
        }
    }

    /** What the resource and shader packs the person added are called, for the files an update is asked for alone. */
    private fun findNames(files: List<InstalledContent>) {
        nameJob?.cancel()
        nameJob = scope.launch {
            for (file in files) {
                if (file.kind == ContentKind.Mod || !rulesFor(file).canDelete) continue
                try {
                    val _ = projectOf(file)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    continue
                }
            }
        }
    }

    /** The project [file] is of, by its digest, or null where no source knows it. Throws where it could not be asked. */
    private suspend fun projectOf(file: InstalledContent): ProjectDetails? {
        val key = file.key
        if (projects.containsKey(key)) return projects[key]
        val path = file.pathIn(folder)
        val source = tools.projectsOf(file.kind) ?: return null
        val (build, project) = withContext(Dispatchers.IO) {
            val sha1 = DigestAlgorithm.SHA1.of(path)
            val build = source.builds?.identify(listOf(sha1))?.get(sha1)
            build to build?.let { source.project(it.projectId) }
        }
        if (build != null) installed[key] = build
        projects[key] = project
        changed()
        return project
    }

    // ── Whose, and what may be done ─────────────────────────────────────

    /** The build's entry that [file] is, or null where the build names none or its source does not say. */
    private fun entryFor(file: InstalledContent): BuildEntry? = if (isLocal) null else contents?.byPath?.get(file.packPath)

    /**
     * The resource and shader packs the installed build names, read off the record: its contents are a fetch and can fail,
     * and without them each of the pack's own read as the person's.
     */
    private fun packAssets(): Set<String> = if (isLocal) emptySet() else pack.installedManifest?.flatten()?.keys.orEmpty().mapNotNullTo(HashSet()) { path ->
        kindOfDest(path)?.takeIf { it != ContentKind.Mod }?.let { contentKey(it, path.substringAfterLast('/')) }
    }

    /** A source that holds `mods/` to its build owns the folder whole. Otherwise a file the pack placed is the pack's. */
    private fun personOwns(file: InstalledContent): Boolean = when {
        isLocal -> true
        keepsMods -> false
        else -> placed?.let { file.key !in it } ?: false
    }

    private fun rulesFor(file: InstalledContent, problems: Map<String, List<EntryProblem>> = emptyMap(), assets: Set<String> = packAssets()): FileRules =
        fileRules(file, entryFor(file), personOwns(file), switches[file.packPath], problems[file.packPath].orEmpty(), file.key in assets)

    private fun find(ref: FileRef): InstalledContent? = items?.firstOrNull { it.fileName == ref.name && it.kind.toProjectKind() == ref.kind }

    private fun view(): PackFilesView {
        val files = items
        val mods = loader
        return PackFilesView(
            files = files?.let(::filesOf),
            takes = buildSet {
                if (isLocal || (!keepsMods && placed != null)) add(ProjectKind.Mod)
                add(ProjectKind.ResourcePack)
                add(ProjectKind.ShaderPack)
            },
            keepsMods = keepsMods,
            mcVersion = mcVersion,
            runs = mods.builds,
            checkFailed = checkFailed,
            builds = builds,
        )
    }

    private fun filesOf(files: List<InstalledContent>): List<PackFile> {
        val dir = folder
        val build = if (isLocal) null else contents
        val problems = build?.problems(switches).orEmpty()
        val assets = packAssets()
        val packKeys = build?.let { placedKeysFrom(it.byPath.keys) } ?: placed.orEmpty()
        val present = files.mapTo(HashSet()) { it.ref }
        val on = files.filter { it.enabled }.mapTo(HashSet()) { it.ref }
        fun nameOf(id: String) = files.firstOrNull { file -> file.provides.any { it.id.equals(id, ignoreCase = true) } }?.displayName ?: id
        return files.map { file ->
            val entry = entryFor(file)
            val rules = rulesFor(file, problems, assets)
            val project = projects[file.key]
            val asset = file.kind != ContentKind.Mod
            PackFile(
                ref = file.toRef(),
                title = fileTitle(file, project, entry),
                version = file.version,
                about = entry?.about?.takeIf { asset && it.isNotBlank() },
                on = rules.on,
                owner = if (file.key in packKeys) FileOwner.Pack else FileOwner.Person,
                optional = entry?.switchable == true,
                canSwitch = rules.canSwitch,
                canDelete = rules.canDelete,
                picture = entry?.iconUrl?.takeIf { asset && it.isNotBlank() }?.let { FilePicture.Address(it) } ?: tools.pictures[pictureKey(dir, file)],
                page = file.homepageUrl ?: project?.pageUrl,
                // An update answered before the contents were read can be of a file that turns out to be the pack's.
                update = updates[file.ref]?.takeIf { rules.canDelete }?.let { FileUpdate(it.installedVersion, it.versionNumber) },
                warning = when {
                    file.packPath in unswitched -> FileWarning.NotSwitched
                    rules.problem != null -> FileWarning.Rule(rules.problem)
                    else -> needs[file.ref]?.firstOrNull()?.toWarning(::nameOf)
                        // Of a mod still there and on: one deleted or turned off since asks for nothing.
                        ?: behind[file.ref]?.takeIf { file.ref in present && it.neededByRef in on }?.let { FileWarning.Behind(it.neededBy, it.pinned.versionNumber) }
                },
            )
        }
    }

    // ── Changed ─────────────────────────────────────────────────────────

    /**
     * An optional mod of the pack goes through the pack's own choice, so it outlives an update, and all of them in one
     * write. A file of the person's is renamed on disk.
     */
    fun switch(files: List<FileRef>, on: Boolean) = act {
        val rows = files.mapNotNull(::find).filter { rulesFor(it).canSwitch }
        val (optional, own) = rows.partition { rulesFor(it).optional }
        if (optional.isNotEmpty()) choose(optional, on)
        if (own.isNotEmpty()) {
            val dir = folder
            own.forEach { val _ = tools.manager.setEnabled(dir, it.kind, it.fileName, on) }
            rescan()
        }
    }

    private fun choose(rows: List<InstalledContent>, on: Boolean) {
        val build = contents ?: return
        // Shown at once and composed onto by the next flip. The files are switched behind it.
        switches = rows.fold(switches) { now, row -> build.switched(now, row.packPath, on) }
        val written = tools.optional.choose(pack, build, build.toggles(switches))
        changed()
        act {
            if (written.await()) {
                unswitched = emptySet()
            } else {
                unswitched = unswitched + rows.map { it.packPath }
                contents?.let { switches = it.switches(pack.optionalContent) }
            }
            changed()
        }
    }

    fun delete(files: List<FileRef>) = act {
        val dir = folder
        files.mapNotNull(::find).filter { rulesFor(it).canDelete }.forEach { val _ = tools.manager.delete(dir, it.kind, it.fileName) }
        rescan()
    }

    fun add(kind: ProjectKind, files: List<PickedFile>) = act {
        if (kind !in view().takes) return@act
        val sources = tools.copies.onDisk(files)
        try {
            if (sources.paths.isNotEmpty()) tools.manager.addFiles(folder, kind.toContentKind(), sources.paths)
        } finally {
            sources.discard()
        }
        rescan()
    }

    // ── Newer ───────────────────────────────────────────────────────────

    /**
     * Asks what is newer for the files the person may replace. The pack's own mods go along for the check of pinned
     * builds alone, since either side can pin a library the other carries.
     */
    fun check(force: Boolean) {
        checkJob?.cancel()
        checkJob = scope.launch {
            val all = items ?: return@launch
            val own = all.filter { rulesFor(it).canDelete }
            // With no game version nothing is asked, and nothing is claimed either.
            if (own.isEmpty() || mcVersion.isBlank()) return@launch
            try {
                val found = tools.updater.check(
                    instanceDir = folder,
                    items = own,
                    sourceOf = { tools.projectsOf(it)?.builds },
                    mcVersion = mcVersion,
                    runs = loader.builds,
                    force = force,
                    context = all.filter { it.kind == ContentKind.Mod },
                )
                updates = found.updates
                behind = found.behind
                checkFailed = !found.complete
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // What was found before stands: a check that could not run is no word that it is gone.
                log.warn("checking {} for updates failed", pack.displayName, e)
                checkFailed = true
            }
            changed()
        }
    }

    fun update(files: List<FileRef>) = act {
        val rows = files.mapNotNull(::find).filter { rulesFor(it).canDelete }
        val targets = rows.mapNotNull { row -> updates[row.ref]?.let { InstanceContentUpdater.Target(it, rulesFor(row).on) } }
        val _ = start(targets)
    }

    /** Puts [build] where the file is, by the same way an update goes, on or off as it was. */
    fun swap(ref: FileRef, build: ProjectBuild) = act {
        val row = find(ref)?.takeIf { rulesFor(it).canDelete } ?: return@act
        val swap = build.swapFor(row.ref, row.version) ?: return@act
        builds = builds?.copy(swappingTo = build.id)
        if (!start(listOf(InstanceContentUpdater.Target(swap, rulesFor(row).on))) { builds = null }) builds = builds?.copy(swappingTo = null)
        changed()
    }

    private fun start(targets: List<InstanceContentUpdater.Target>, finished: () -> Unit = {}): Boolean =
        tools.updater.start(pack.id, folder, pack.displayName, targets) {
            withContext(serial) {
                rescan()
                if (tools.updater.runs.value[pack.id]?.finished == true) {
                    finished()
                    changed()
                    // Asked again: only that tells a swap that kept its file name from an update still waiting.
                    if (viewers.isNotEmpty()) check(force = true)
                }
            }
        }

    // ── Builds and pages ────────────────────────────────────────────────

    fun showBuilds(ref: FileRef) = act {
        // The lookup for the file before is taken down first, or its answer lands under this one's name.
        buildsJob?.cancel()
        val row = find(ref) ?: return@act
        builds = FileBuilds(ref)
        changed()
        buildsJob = scope.launch {
            val read = try {
                val project = projectOf(row)
                if (project == null) {
                    FileBuilds(ref, unknown = true)
                } else {
                    val all = withContext(Dispatchers.IO) { tools.projectsOf(row.kind)?.builds?.of(project.id).orEmpty() }
                    FileBuilds(ref, all, installed[row.key]?.id)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.warn("reading the builds of {} failed", ref.name, e)
                FileBuilds(ref, failed = true)
            }
            builds = read
            changed()
        }
    }

    fun hideBuilds() = act {
        buildsJob?.cancel()
        builds = null
        changed()
    }

    fun findPage(ref: FileRef) = act {
        val row = find(ref)?.takeIf { it.homepageUrl == null } ?: return@act
        try {
            val _ = projectOf(row)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.debug("the page of {} could not be looked up: {}", ref.name, e.message)
        }
    }

    private companion object {
        val log = LoggerFactory.getLogger(PackFilesModel::class.java)
        const val PICTURES_AT_ONCE = 8

        /** How long changes are gathered into one drawing: one frame. */
        val TOGETHER = 16.milliseconds
    }
}
