package dev.hivens.pack.page.content

import dev.hivens.pack.mods.api.OptionalChoices
import dev.hivens.packs.api.RunningPackSource
import dev.hivens.packs.api.BuildContents
import dev.hivens.packs.api.BuildEntry
import dev.hivens.packs.api.EntryProblem
import dev.hivens.packs.api.SourcePackWork
import dev.hivens.packs.api.problems
import dev.hivens.packs.api.switched
import dev.hivens.packs.api.switches
import dev.hivens.packs.api.toggles
import dev.hivens.pack.content.ContentKind
import dev.hivens.pack.content.folderName
import dev.hivens.pack.content.ContentRef
import dev.hivens.pack.content.OffPacks
import dev.hivens.pack.content.PackFileRecord
import dev.hivens.pack.page.packPageEngine
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.catalogue.api.ProjectDetails
import dev.hivens.catalogue.api.ProjectIcons
import dev.hivens.catalogue.api.ProjectListing
import dev.hivens.launch.api.loader.LoaderMods
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackOrigin
import dev.hivens.manifest.flatten
import dev.hivens.pack.scan.DependencyIssue
import dev.hivens.pack.scan.dependencyIssues
import dev.hivens.pack.scan.InstalledContent
import dev.hivens.pack.content.InstanceContentManager
import dev.hivens.pack.content.ContentFolderWatch
import dev.hivens.pack.scan.InstanceContentScanner
import dev.hivens.launcher.instance.InstanceContentUpdater
import dev.hivens.launcher.instance.ModUpdate
import dev.hivens.pack.scan.pathIn
import dev.hivens.launcher.instance.swapFor
import dev.hivens.filepicker.api.PickedCopies
import dev.hivens.filepicker.api.FilePick
import dev.hivens.filepicker.api.FileRequest
import dev.hivens.filepicker.api.pickFiles
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest

internal enum class ContentFilter(val kind: ContentKind?) {
    All(null), Mods(ContentKind.Mod), ResourcePacks(ContentKind.ResourcePack), ShaderPacks(ContentKind.ShaderPack)
}

/** Whether a row is on, off, or either -- as the row itself reads it. */
internal enum class ContentStatus { Any, Enabled, Disabled }

/** Who put a file there: the pack, or the player. */
internal enum class ContentOwner { Any, Pack, User }

/**
 * The axes that narrow WITHIN a section, as opposed to [ContentFilter], which
 * chooses the section itself. Optional is not a kind of thing -- it is a property
 * of a mod the pack curates -- and neither is on-or-off, or who added it, so none
 * of the three belongs in a row of section chips.
 */
internal data class ContentFilters(
    val optionalOnly: Boolean = false,
    val status: ContentStatus = ContentStatus.Any,
    val owner: ContentOwner = ContentOwner.Any,
) {
    /** How many axes are narrowing the list right now -- what the trigger badges. */
    val activeCount: Int =
        (if (optionalOnly) 1 else 0) +
            (if (status != ContentStatus.Any) 1 else 0) +
            (if (owner != ContentOwner.Any) 1 else 0)

    val isEmpty: Boolean get() = activeCount == 0
}

/** Pre-resolved icon for a content row: embedded/probed jar bytes, a remote URL, or none. */
internal sealed class ContentIconState {
    class Bytes(val data: ByteArray) : ContentIconState()
    class Url(val url: String) : ContentIconState()
    object None : ContentIconState()
}

/**
 * State holder for [ContentTabPane]. Owns the scan of what is installed, the
 * contents of the build that say which of it the pack curates, the icon and project
 * caches, and every mutation (toggle, add, delete). The composable renders these
 * and forwards intents.
 *
 * A rescan follows every mutation from in here, so no caller has to remember to
 * ask for one, and the icon prefetch is re-launched with the new list -- the
 * previous one cancelled, the cache keyed by kind and file name, so a toggle
 * re-resolves nothing.
 */
@Stable
internal class ContentTabState(
    initialInstance: PackInstance,
    val instanceDir: Path,
    private val scanner: InstanceContentScanner,
    private val manager: InstanceContentManager,
    /** What the source of a pack does to its packs, asked as the tab opens and as the record is rewritten. */
    private val workOf: (PackInstance) -> SourcePackWork?,
    private val running: RunningPackSource,
    /** Which of the mods a build leaves to the person are on, null where nothing keeps it. */
    private val optional: OptionalChoices?,
    /** The pictures of files whose archive has none, from the sources of their projects. Null where there is no catalogue. */
    private val projectIcons: ProjectIcons?,
    /** Where a file of a kind is looked up and updated from, null where no source of projects is brought in. */
    private val projectsOf: (ContentKind) -> ProjectListing?,
    /** What a loader makes of mods on a Minecraft version. */
    private val modsOf: (loader: String?, mcVersion: String) -> LoaderMods,
    private val updater: InstanceContentUpdater,
    private val watch: ContentFolderWatch,
    /**
     * Answers that outlive this tab. Read straight into [iconCache] when a scan
     * lands, so a return visit paints the icons it already knew on the first
     * frame instead of re-hashing every jar in the folder to find them again.
     */
    private val icons: ContentIconStore,
    private val scope: CoroutineScope,
    /**
     * Where a change to the files on disk runs.
     *
     * The app's scope, not the screen's. Enabling, disabling and deleting were
     * launched on the composition, so leaving the tab part-way through cancelled
     * them: a bulk delete of forty mods removed some and left the rest, and the list
     * on the way back disagreed with what was asked for. What the tab reads may stop
     * when the tab goes; what it has already told the disk to do may not.
     */
    private val writeScope: CoroutineScope,
    /** Where a picked file with no path is copied before it is added. */
    private val copies: PickedCopies,
) {
    /**
     * The record this tab is looking at. It is rewritten under the tab -- an
     * optional flipped in the settings window, a build applied on the app scope,
     * a detach -- and the tab is one of its readers, not its owner, so it follows
     * rather than keeps the copy it opened with. Writing back from a captured
     * copy is also how a rename made meanwhile got clobbered.
     */
    var instance by mutableStateOf(initialInstance)
        private set

    /** What the source of [instance] does to its packs. Kept, since every row asks. */
    private var work by mutableStateOf(workOf(initialInstance))

    /**
     * A detached instance is fully user-owned: any mod can be toggled (a
     * `.disabled` rename) or deleted. A pack whose source says what its build
     * contains keeps the required files locked and still lets the user flip the
     * OPTIONAL ones, through the pack's own choice and not by a raw rename, so it
     * survives a pack update. Any other tracked pack answers through [placed]
     * instead, per file.
     *
     * Read off [instance] rather than fixed at construction: a detach turns a
     * tracked pack into a local one without the tab being rebuilt.
     */
    val isLocal: Boolean get() = instance.packRef.origin == PackOrigin.Local

    /** Whether the pack's source holds `mods/` to its build, see [SourcePackWork.keepsModsToTheBuild]. */
    val keepsMods: Boolean get() = !isLocal && work?.keepsModsToTheBuild == true

    /**
     * Selection keys for the files the pack itself placed, or null when this
     * instance keeps no record of that.
     *
     * A source that says what its builds contain answers the same question by that
     * and does not need this. Every other tracked source did not answer it at all, and the only
     * safe reading of "unknown" was that the pack owned the lot -- so a Modrinth
     * pack showed its mods with no switch, no delete, no way to add one, and
     * counted the player's own files among the pack's. With the record, the
     * question is answered per file, exactly as far as it is actually known.
     */
    private var placed by mutableStateOf<Set<String>?>(null)

    /** Null until the first scan lands, which the pane renders as loading. */
    var items by mutableStateOf<List<InstalledContent>?>(null)
        private set

    var query by mutableStateOf("")
    var filter by mutableStateOf(ContentFilter.All)
    var filters by mutableStateOf(ContentFilters())

    var selectedKeys by mutableStateOf(emptySet<String>())
        private set
    var pendingDelete by mutableStateOf<InstalledContent?>(null)
        private set
    var pendingBulkDelete by mutableStateOf<List<InstalledContent>>(emptyList())
        private set

    // -- updates --------------------------------------------------------------

    /**
     * What its source says is newer, per installed file. Empty until a check runs,
     * which is not the same as "everything is current" -- [checked] separates the
     * two, so the toolbar can stay quiet instead of claiming a folder is up to
     * date before anyone has asked.
     */
    var updates by mutableStateOf<Map<ContentRef, ModUpdate>>(emptyMap())
        private set
    var checkingUpdates by mutableStateOf(false)
        private set
    var checked by mutableStateOf(false)
        private set

    /**
     * The last check could not be completed. Distinct from finding nothing: one
     * says the folder is current, the other says nobody managed to ask.
     */
    var checkFailed by mutableStateOf(false)
        private set

    /** The batch this instance has in flight, or the outcome of its last one. */
    var updateRun by mutableStateOf<InstanceContentUpdater.Run?>(null)
        private set

    /** The row whose version list is open, and what has been loaded for it. */
    var versionsOf by mutableStateOf<InstalledContent?>(null)
        private set
    var versionList by mutableStateOf<List<ProjectBuild>?>(null)
        private set
    /**
     * Two different empty lists, and they need different words: the source has no
     * record of this file at all, or it has and the fetch did not come back.
     */
    var versionsUnknown by mutableStateOf(false)
        private set
    var versionsFailed by mutableStateOf(false)
        private set
    var switchingTo by mutableStateOf<String?>(null)
        private set

    /**
     * What each enabled mod needs and nothing enabled meets, read from the archives
     * themselves. Local, so it is known as soon as the scan lands and follows every
     * toggle.
     */
    val dependencyProblems: Map<ContentRef, List<DependencyIssue>> by derivedStateOf {
        val mods = modsOf(instance.cachedManifest?.loaderName, instance.cachedManifest?.minecraftVersion.orEmpty())
        dependencyIssues(items.orEmpty(), mods.manifests, mods.satisfies)
    }

    /** The name of whatever provides mod id [id], for a sentence about it, or the id itself. */
    fun providerName(id: String): String =
        items.orEmpty().firstOrNull { c -> c.provides.any { it.id.equals(id, ignoreCase = true) } }?.displayName ?: id

    /**
     * Rows older than the build another installed mod pinned, from the last check.
     * Shown on the row with its update offered, and never swapped on their own.
     */
    var behind by mutableStateOf<Map<ContentRef, InstanceContentUpdater.PinBehind>>(emptyMap())
        private set

    /**
     * [behind] for rows still on disk under the name they were found by, while the
     * mod that needs the newer build is still there and on: a warning about a mod
     * that was deleted or turned off since would name something no longer loaded.
     */
    val liveBehind: Map<ContentRef, InstanceContentUpdater.PinBehind> by derivedStateOf {
        val present = items.orEmpty().filter { it.enabled }.mapTo(mutableSetOf()) { ContentRef(it.kind, it.fileName) }
        val all = items.orEmpty().mapTo(mutableSetOf()) { ContentRef(it.kind, it.fileName) }
        behind.filter { (ref, pin) -> ref in all && pin.neededByRef in present }
    }

    /**
     * Updates for rows that are still on disk under the name they were found by, and
     * that the player may still replace.
     *
     * An applied update renames the file, so its entry here would otherwise keep
     * offering a version that is already installed until the next check came back.
     * And a check can answer before the build's contents are read, about a row that
     * turns out to be the pack's: applied, the next sync puts the pack's file back
     * beside the replacement.
     */
    val liveUpdates: Map<ContentRef, ModUpdate> by derivedStateOf {
        val replaceable = items.orEmpty().filter { rulesFor(it).canDelete }.mapTo(mutableSetOf()) { ContentRef(it.kind, it.fileName) }
        updates.filterKeys { it in replaceable }
    }

    /** Rows the player may actually have replaced, which is what "update all" means here. */
    val updatable: List<InstalledContent> by derivedStateOf {
        items.orEmpty().filter { rulesFor(it).canDelete }
    }

    /**
     * Icons for every scanned item, off-screen rows included, so scrolling is
     * instant and a row swaps once (placeholder to final) instead of cascading
     * fill, initials, remote, jar as it comes into view.
     */
    val iconCache = mutableStateMapOf<String, ContentIconState>()

    /** The icons the installed build gives its own resource and shader packs, see [iconsOf]. */
    private val packIcons: Map<String, ContentIconState> by derivedStateOf { if (isLocal) emptyMap() else iconsOf(contents) }

    // The project a file is of, resolved by its hash, cached per item. Powers
    // the open-page action and fills details a sparse archive leaves blank.
    private val projectCache = mutableStateMapOf<String, ProjectDetails?>()

    // The build a file IS, resolved by the same hash lookup the project
    // resolution already pays for. The version picker needs it to mark which row of
    // the list the instance is actually sitting on.
    private val versionCache = mutableStateMapOf<String, ProjectBuild>()

    /** What the installed build contains, where its source says it. */
    private var contents by mutableStateOf<BuildContents?>(null)

    /** The build [contents] was read for, null until one is. */
    private var contentsOf: String? = null

    /** Which of the build's files are on as the player has them set, by path. */
    private var switches by mutableStateOf<Map<String, Boolean>>(emptyMap())

    /** The files whose last switch could not be written, by path. They are as they were, and their rows say so until a switch is written. */
    var unswitched by mutableStateOf<Set<String>>(emptySet())
        private set

    /**
     * The resource and shader packs the installed build names, by selection key, read
     * off the record rather than its contents. Those are a fetch and can fail,
     * and without them every one of the pack's assets read as the player's own: a
     * required one could be switched off or deleted, and offered a catalogue update
     * that the next sync would put back beside.
     */
    private val installedAssetKeys: Set<String> by derivedStateOf {
        if (isLocal) return@derivedStateOf emptySet()
        instance.installedManifest?.flatten()?.keys.orEmpty().mapNotNullTo(HashSet()) { path ->
            kindOfDest(path)?.takeIf { it != ContentKind.Mod }?.let { contentKey(it, path.substringAfterLast('/')) }
        }
    }

    /** Filenames the pack lets the player turn off: its optional mods. */
    private val optionalNames: Set<String> by derivedStateOf {
        contents?.optional.orEmpty().mapTo(HashSet()) { it.fileName }
    }

    /** What is wrong with the pack's files as the player has them set, by path. Once per change, not per row. */
    private val packProblems: Map<String, List<EntryProblem>> by derivedStateOf { contents?.problems(switches).orEmpty() }

    /**
     * Whether the optional axis has anything to offer. A local pack curates nothing
     * and a pack whose build names nothing optional would give that filter an
     * empty list to show, which is worse than not offering it at all.
     */
    val hasOptional: Boolean by derivedStateOf { optionalNames.isNotEmpty() }

    /**
     * Everything the pack ships that this tab can show, as selection keys.
     *
     * Keyed by kind as well as name, since the same file name in two folders is two
     * different rows. Files outside the folders this tab lists, configs and scripts,
     * have no row to classify and are skipped.
     */
    private val packContentKeys: Set<String> by derivedStateOf {
        contents?.let { build -> placedKeysFrom(build.byPath.keys) } ?: placed.orEmpty()
    }

    /** Whether the pack curates anything here, which is what the owner axis sorts by. */
    val hasPackContent: Boolean by derivedStateOf { packContentKeys.isNotEmpty() }

    /** What the list shows: the scan narrowed by the section, the filters and the search. */
    val visible: List<InstalledContent> by derivedStateOf {
        filterContent(
            items          = items.orEmpty(),
            query          = query,
            filter         = filter,
            filters        = filters,
            optionalNames  = optionalNames,
            packKeys       = packContentKeys,
            effectiveOn    = { rulesFor(it).effectiveEnabled },
            nameOf         = ::nameOf,
        )
    }

    /** How many rows the scan holds before the filters narrow it -- the panel's denominator. */
    val scannedCount: Int by derivedStateOf { items.orEmpty().size }

    /** The ticked rows, in list order. */
    val picked: List<InstalledContent> by derivedStateOf {
        items.orEmpty().filter { it.selectionKey() in selectedKeys }
    }

    /**
     * How many of [picked] the pack owns. Anything may be ticked; what stops an
     * action is the pack owning some of what was ticked, and naming the count is
     * the difference between a dead button and one that explains itself.
     */
    val lockedCount: Int by derivedStateOf { lockedCount(picked, ::userOwns, ::entryFor, installedAssetKeys) }

    // Cancelled and replaced whenever the list changes, so a rescan does not
    // leave a previous prefetch racing the new one over the same keys.
    private var iconJob: Job? = null

    /** The names being asked for, replaced with every scan like [iconJob]. */
    private var namesJob: Job? = null

    /** The open row's version lookup, for the same reason [iconJob] exists. */
    private var versionsJob: Job? = null

    /**
     * The installed list and its icons, alongside what the build contains where the
     * source says it. Alongside rather than after: that is a network fetch and only
     * decides how rows are labelled, so waiting for it would hold the list, a local
     * directory read, behind the slowest thing on the screen. The packs an earlier
     * launcher left switched off come after the list for the same reason.
     */
    suspend fun load() = coroutineScope {
        work = workOf(instance)
        launch { readContents() }
        rescan()
        // Not under the game, which holds the packs it has selected and writes its options as it exits.
        if (running.runningPackInstanceId.value == instance.id) return@coroutineScope
        if (withContext(NonCancellable) { OffPacks.putBackIfFree(instanceDir) }.isNotEmpty()) rescan()
    }

    /**
     * Takes a rewritten record. A new build means different contents, so the rows
     * are re-classified against the one that is actually installed; anything else
     * only has to re-seed the optional state, which is the field the settings window
     * writes to as well.
     *
     * "New build" is asked of the contents that are loaded rather than of the record
     * this replaces: a re-seed cancelled halfway -- another write lands while the
     * fetch is in flight -- would otherwise leave the tab classifying rows against
     * the previous build's with nothing left to say so.
     */
    suspend fun adopt(updated: PackInstance) {
        if (updated == instance) return
        instance = updated
        work = workOf(updated)
        val read = contents
        if (read == null || contentsOf != updated.installedVersion) readContents() else seedChoice(read, updated)
    }

    private fun seedChoice(build: BuildContents, from: PackInstance) {
        switches = build.switches(from.optionalContent)
    }

    private suspend fun readContents() {
        val at = instance
        val reader = work?.contents
        val read = if (reader == null) null else try {
            withContext(Dispatchers.IO) { reader.read(at.packRef.id, at.installedVersion) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        contents = read
        contentsOf = if (read != null) at.installedVersion else null
        if (read != null) seedChoice(read, instance)
    }

    /**
     * Rescans whenever the content folders change underneath the launcher.
     *
     * A player who drops a jar into `mods/` from a file manager expects to find it
     * listed when they switch back. Every other rescan here follows a mutation made
     * from inside this screen, so before this the only way to see an outside change
     * was to leave the tab and come back.
     *
     * Runs for as long as it is collected -- the effect that starts it is keyed on
     * this state, so leaving the screen stops the polling.
     */
    suspend fun watchContentFolders() {
        watch.changes(instanceDir).collect { rescan() }
    }

    private suspend fun rescan() {
        val scanned = withContext(Dispatchers.IO) { scanner.scan(instanceDir) }
        // Re-read alongside the scan rather than once at open: an update rewrites
        // the record and the folder together, and the rows would otherwise keep
        // classifying against the file set of the build that was replaced.
        val placedKeys = withContext(Dispatchers.IO) { placedKeysFrom(PackFileRecord.placedIn(instanceDir)) }
        // Written on the composition's thread, for the reason the icon prefetch
        // gives below. A rescan that follows a change to the disk runs on the app's
        // scope, and these fields used to be assigned from whichever IO thread that
        // left it on.
        withContext(Dispatchers.Main) {
            placed = placedKeys
            items = scanned
            prefetchIcons(scanned)
            prefetchNames(scanned)
        }
    }

    /**
     * Asks the source what the resource and shader packs the player added are called. Only for the rows an update is
     * asked for, whose digests that question sends as well. One that could not be asked about is asked again after the
     * next scan.
     */
    private fun prefetchNames(list: List<InstalledContent>) {
        namesJob?.cancel()
        namesJob = scope.launch {
            for (c in list) {
                if (c.kind == ContentKind.Mod || !rulesFor(c).canDelete) continue
                try {
                    val _ = resolveProject(c)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    continue
                }
            }
        }
    }

    /** What the row of [content] is called, see [contentName]. */
    fun nameOf(content: InstalledContent): String = contentName(content, projectCache[content.selectionKey()], entryFor(content))

    /** What the build says a resource or shader pack of its own is, or null. */
    fun aboutOf(content: InstalledContent): String? = entryFor(content)?.about?.takeIf { content.kind != ContentKind.Mod && it.isNotBlank() }

    /**
     * Embedded icon first (free), then a source by file hash, then a probe of the
     * jar, then nothing and the row draws a letter. Bounded concurrency keeps a
     * big pack from stampeding the network and the disk at once.
     *
     * Only answers reach the cache. Every rescan cancels the prefetch in flight,
     * and a file that has just been installed is precisely the one being resolved
     * when the next rescan lands, so a cancellation written down as "no icon"
     * would single out the mod the person had just chosen.
     */
    private fun prefetchIcons(list: List<InstalledContent>) {
        // What the process already knows, taken synchronously and before anything
        // is drawn. Only what is left over is worth a coroutine.
        list.forEach { c ->
            val key = c.selectionKey()
            if (iconCache.containsKey(key)) return@forEach
            icons.get(storeKey(c))?.let { iconCache[key] = it }
        }
        iconJob?.cancel()
        iconJob = scope.launch {
            val gate = Semaphore(ICON_PREFETCH_CONCURRENCY)
            withContext(Dispatchers.IO) {
                for (c in list) {
                    val key = c.selectionKey()
                    if (iconCache.containsKey(key)) continue
                    launch {
                        val resolved = gate.withPermit {
                            val file = fileOf(c)
                            val embedded = c.iconBytes
                            // The archive's own art, which is local and final.
                            val probed = { scanner.probeJarIcon(file)?.let { ContentIconState.Bytes(it) } }
                            when {
                                embedded != null -> ContentIconState.Bytes(embedded)
                                else -> try {
                                    projectIcons?.of(file, c.kind.toProjectKind().projectType)?.let { ContentIconState.Url(it) }
                                        ?: probed()
                                        ?: ContentIconState.None
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    // The catalogue could not be ASKED. The archive
                                    // can still answer, and its answer is final; a
                                    // letter is not, so where the archive has
                                    // nothing either, nothing is written down and
                                    // the next scan asks again. Writing the letter
                                    // here is what kept a just-installed mod on one
                                    // for the rest of the visit.
                                    probed()
                                }
                            }
                        } ?: return@launch
                        icons.put(storeKey(c), resolved)
                        // Resolved off-thread, written on the composition's own
                        // thread. Assigning straight from a worker used whatever
                        // snapshot the coroutine had inherited and threw once that
                        // one had been left behind; giving each worker a snapshot
                        // of its own only moved the failure, since a dozen of them
                        // then applied against each other and conflicted. There is
                        // one thread this map may be written from and this is it.
                        withContext(Dispatchers.Main) { iconCache[key] = resolved }
                    }
                }
            }
        }
    }

    /** What one row may do, given the pack's contract and who owns the instance. */
    fun rulesFor(content: InstalledContent): ContentRowRules = contentRowRules(
        content         = content,
        entry           = entryFor(content),
        userOwned       = userOwns(content),
        optionalEnabled = switches[content.packPath()],
        problems        = packProblems[content.packPath()].orEmpty(),
        packFile        = content.selectionKey() in installedAssetKeys,
    )

    /**
     * Whether this row is the player's to edit freely.
     *
     * A detached instance is all theirs. A source that holds `mods/` to its build owns
     * the folder whole and answers no. Anything else goes by the record: a file
     * the pack placed is the pack's, a file beside it is not -- and an update
     * only ever touches what the record names, so editing the rest is safe.
     */
    private fun userOwns(content: InstalledContent): Boolean = when {
        isLocal   -> true
        keepsMods -> false
        else      -> placed?.let { content.selectionKey() !in it } ?: false
    }

    /**
     * Whether the player may put their own files into this instance at all.
     *
     * The same reasoning one step up: what an update leaves alone is what the
     * record does not name, so a source that keeps one can be added to.
     */
    val canAddContent: Boolean get() = isLocal || (!keepsMods && placed != null)

    fun iconFor(content: InstalledContent): ContentIconState? = packIcons[content.selectionKey()] ?: iconCache[content.selectionKey()]

    /**
     * Flip one row. An optional mod on a tracked pack goes through the pack's
     * optional-content path, persisted and switched on the launcher scope, so
     * navigating away mid-flip still reaches disk, and the choice survives a pack
     * update. A user-owned file is renamed on disk -- on the app's scope, for the
     * same reason. A required mod does neither.
     */
    fun toggle(content: InstalledContent, enabled: Boolean) {
        val rules = rulesFor(content)
        when {
            rules.optional -> choose(listOf(content), enabled)
            rules.showToggle -> writeScope.launch {
                manager.setEnabled(instanceDir, content.kind, content.fileName, enabled)
                rescan()
            }
        }
    }

    /**
     * Sets the optional files among [rows] and hands the whole choice to the launcher. Whole-selection writes supersede each
     * other there, so a rapid pair reaches the record as one value and the re-seed that follows agrees with what is on
     * screen. No rescan: [switches] already drives the rows, and the files are switched behind it. A choice that could not
     * be written goes back to what the record has.
     */
    private fun choose(rows: List<InstalledContent>, on: Boolean) {
        val build = contents ?: return
        switches = rows.fold(switches) { now, row -> build.switched(now, row.packPath(), on) }
        val written = optional?.choose(instance, build, build.toggles(switches))
        scope.launch {
            if (written?.await() == true) {
                unswitched = emptySet()
            } else {
                unswitched = unswitched + rows.map { it.packPath() }
                contents?.let { seedChoice(it, instance) }
            }
        }
    }

    /**
     * The same routing a single row does, over a whole selection.
     *
     * A bulk action that knew only the on-disk half wrote there for both, and
     * since the list renders from the optional state, the pack's mods appeared
     * not to react at all -- the write went somewhere nothing was reading, and
     * the next sync would have undone it. The optional half is folded into one
     * state and persisted once: applying the toggles one at a time from a
     * captured state would keep only the last.
     */
    fun setEnabledForSelection(targets: List<InstalledContent>, enable: Boolean) {
        val (optional, onDisk) = targets.filter { rulesFor(it).showToggle }.partition { rulesFor(it).optional }
        if (optional.isNotEmpty()) choose(optional, enable)
        if (onDisk.isNotEmpty()) {
            writeScope.launch {
                onDisk.forEach { manager.setEnabled(instanceDir, it.kind, it.fileName, enable) }
                rescan()
            }
        }
        clearSelection()
    }

    // -- selection ------------------------------------------------------------

    fun setSelected(key: String, on: Boolean) {
        selectedKeys = if (on) selectedKeys + key else selectedKeys - key
    }

    fun clearSelection() {
        selectedKeys = emptySet()
    }

    // -- add / delete ---------------------------------------------------------

    /**
     * Drop files into the folder the active filter points at (mods by default).
     *
     * The dialog belongs to the window through [pick], which is null where the window
     * offers none, and then nothing happens. The answer is awaited on the screen's
     * scope, so files picked after the tab has gone are not added. Once files are
     * chosen, the copy is the disk's business and runs to the end wherever the reader
     * goes, and so does the copy [copies] first makes of a file handed over without a path.
     */
    fun addFiles(pick: ((FilePick) -> Unit)?, title: String) {
        pick ?: return
        scope.launch {
            val kind = filter.kind ?: ContentKind.Mod
            val extensions = if (kind == ContentKind.Mod) listOf("jar") else listOf("zip")
            val picked = pickFiles(pick, FileRequest(title = title, extensions = extensions, multiple = true)).getOrNull()
            if (picked.isNullOrEmpty()) return@launch
            writeScope.launch {
                val sources = copies.onDisk(picked)
                try {
                    if (sources.paths.isEmpty()) return@launch
                    manager.addFiles(instanceDir, kind, sources.paths)
                } finally {
                    sources.discard()
                }
                rescan()
            }
        }
    }

    fun requestDelete(content: InstalledContent) {
        pendingDelete = content
    }

    fun requestBulkDelete() {
        pendingBulkDelete = picked
    }

    fun cancelDelete() {
        pendingDelete = null
        pendingBulkDelete = emptyList()
    }

    /**
     * Carry out whichever delete was asked for. A bulk delete takes the ticks
     * down with it; a single row from its own menu leaves a selection alone,
     * since it was never acting on one.
     */
    fun confirmDelete() {
        val single = pendingDelete
        val bulk = pendingBulkDelete
        pendingDelete = null
        pendingBulkDelete = emptyList()
        val targets = if (single != null) listOf(single) else bulk
        if (targets.isEmpty()) return
        writeScope.launch {
            targets.forEach { manager.delete(instanceDir, it.kind, it.fileName) }
            if (single == null) withContext(Dispatchers.Main) { clearSelection() }
            rescan()
        }
    }

    // -- updates --------------------------------------------------------------

    /**
     * Ask the source what is newer for the files this instance may replace.
     *
     * Runs once when the tab opens and again on demand. Only the editable rows
     * are asked about: a mod the pack owns cannot be swapped from here, and
     * offering an update that the next pack sync would undo is worse than not
     * offering one.
     */
    suspend fun checkUpdates(force: Boolean = false) {
        val targets = updatable
        val mcVersion = instance.cachedManifest?.minecraftVersion.orEmpty()
        // Nothing to ask about, or nothing to ask WITH. An instance whose manifest
        // has not been read yet has no game version to match against, and saying
        // "everything is up to date" off the back of a question never asked is the
        // one answer here that would be a lie.
        // Every field is written on the composition's thread: a finished batch calls
        // this from the app's scope.
        if (targets.isEmpty()) {
            withContext(Dispatchers.Main) { checked = true }
            return
        }
        if (mcVersion.isBlank()) return
        withContext(Dispatchers.Main) { checkingUpdates = true }
        try {
            val outcome = updater.check(
                instanceDir = instanceDir,
                items       = targets,
                sourceOf    = { projectsOf(it)?.builds },
                mcVersion   = mcVersion,
                runs        = runs,
                force       = force,
                // The pack's own mods too, for the pinned-build check alone: either
                // side can pin a library the other side carries.
                context     = items.orEmpty().filter { it.kind == ContentKind.Mod },
            )
            // Whatever came back is worth keeping even when the round was not
            // complete; what the round could not answer is reported separately
            // rather than drawn as an answer.
            withContext(Dispatchers.Main) {
                updates = outcome.updates
                behind = outcome.behind
                checkFailed = !outcome.complete
                checked = true
            }
        } catch (e: CancellationException) {
            // Leaving the tab cancels this. It is not a failed check, and telling
            // the reader it was would be a notice about their own navigation.
            throw e
        } catch (e: Exception) {
            // The previous answer stands: a check that could not run is not
            // evidence that the updates it found last time have gone away.
            withContext(Dispatchers.Main) { checkFailed = true }
        } finally {
            withContext(NonCancellable + Dispatchers.Main) { checkingUpdates = false }
        }
    }

    /**
     * Follow the batch this instance has running, if any.
     *
     * The run belongs to the app, not to the tab, so coming back to a tab left
     * mid-update finds the line where it actually is. A finished run stays until
     * the screen takes it down, which is what lets it report what failed.
     */
    suspend fun watchUpdateRun() {
        updater.runs.collect { all -> updateRun = all[updater.keyOf(instanceDir)] }
    }

    /**
     * How many updates the confirm gate is currently asking about, or 0 when it
     * is not open. The count is the question -- "update 52 projects?" -- so it is
     * what gets held rather than a bare boolean.
     */
    var pendingUpdateAll by mutableIntStateOf(0)
        private set

    fun requestUpdateAll() {
        pendingUpdateAll = liveUpdates.size
    }

    fun cancelUpdateAll() {
        pendingUpdateAll = 0
    }

    /** Install every update found, in one batch. */
    fun updateAll() {
        pendingUpdateAll = 0
        startUpdates(liveUpdates.values.toList())
    }

    /** Install the one update found for [content]. */
    fun update(content: InstalledContent) {
        liveUpdates[ContentRef(content.kind, content.fileName)]?.let { startUpdates(listOf(it)) }
    }

    private fun startUpdates(chosen: List<ModUpdate>) {
        if (chosen.isEmpty()) return
        val enabledBy = items.orEmpty().associate { ContentRef(it.kind, it.fileName) to rulesFor(it).effectiveEnabled }
        val targets = chosen.map { InstanceContentUpdater.Target(it, enabledBy[it.ref] ?: true) }
        updater.start(instance.id, instanceDir, instance.displayName, targets) {
            rescan()
            // The batch is done with the folder; re-asking is one request and it
            // is the only thing that can tell a swap that kept its file name from
            // an update still waiting.
            if (updater.runs.value[updater.keyOf(instanceDir)]?.finished == true) checkUpdates(force = true)
        }
    }

    // -- versions -------------------------------------------------------------

    /**
     * Open the version list for a row: every build the source has of that project,
     * so a player can move to one that is not simply the newest -- back off a
     * broken release, or forward onto a beta on purpose.
     */
    fun openVersions(content: InstalledContent) {
        // The previous row's lookup is taken down first. Without that, closing one
        // row and opening another let the FIRST answer land under the second row's
        // name -- and picking a build from that list swapped the shown row's file
        // for a jar belonging to a different mod entirely.
        versionsJob?.cancel()
        versionsOf = content
        versionList = null
        versionsFailed = false
        versionsUnknown = false
        versionsJob = scope.launch {
            try {
                val project = resolveProject(content)
                if (project == null) {
                    versionsUnknown = true
                    return@launch
                }
                versionList = withContext(Dispatchers.IO) { projectsOf(content.kind)?.builds?.of(project.id).orEmpty() }
            } catch (e: CancellationException) {
                // The window was closed, or the tab left. Neither is a failure to
                // report back into a window that is no longer there.
                throw e
            } catch (e: Exception) {
                versionsFailed = true
            }
        }
    }

    fun closeVersions() {
        versionsJob?.cancel()
        versionsJob = null
        versionsOf = null
        versionList = null
        versionsFailed = false
        versionsUnknown = false
    }

    /** The version id the open row is currently on, once its hash has been resolved. */
    fun installedVersionId(content: InstalledContent): String? =
        versionCache[content.selectionKey()]?.id

    /**
     * Put [version] where the row's file is. Same path as an update: fetch,
     * check against the published hash, swap, keeping the on/off state.
     */
    fun switchTo(content: InstalledContent, version: ProjectBuild) {
        val ref = ContentRef(content.kind, content.fileName)
        val swap = version.swapFor(ref, content.version) ?: return
        switchingTo = version.id
        val started = updater.start(
            instance.id,
            instanceDir,
            instance.displayName,
            listOf(InstanceContentUpdater.Target(swap, rulesFor(content).effectiveEnabled)),
        ) {
            rescan()
            if (updater.runs.value[updater.keyOf(instanceDir)]?.finished == true) {
                // The batch runs on the app scope; what it changes on screen is
                // written where the screen reads it from.
                withContext(Dispatchers.Main) {
                    switchingTo = null
                    closeVersions()
                }
                checkUpdates(force = true)
            }
        }
        if (!started) switchingTo = null
    }

    /** The loaders whose builds of a mod the pack runs, its own first, as they answer now. */
    val runs: List<String>
        get() = modsOf(instance.cachedManifest?.loaderName, instance.cachedManifest?.minecraftVersion.orEmpty()).builds

    // -- projects -------------------------------------------------------------

    /**
     * The project the item is of, by file hash, cached per item. Null means the
     * source does not index this file and callers fall back to embedded data.
     *
     * Throws when the lookup could not be made, which is a different answer from
     * null and must not be filed as one. A row asked about while the network was
     * down was otherwise recorded as absent from the catalogue for as long as the
     * tab lived, taking its version list and its page link down with it.
     */
    suspend fun resolveProject(content: InstalledContent): ProjectDetails? {
        val key = content.selectionKey()
        if (projectCache.containsKey(key)) return projectCache[key]
        val file = fileOf(content)
        val project = withContext(Dispatchers.IO) {
            val source = projectsOf(content.kind) ?: return@withContext null
            val sha1 = sha1Of(file)
            val build = source.builds?.identify(listOf(sha1))?.get(sha1) ?: return@withContext null
            withContext(Dispatchers.Main) { versionCache[key] = build }
            source.project(build.projectId)
        }
        projectCache[key] = project
        return project
    }

    // -- internals ------------------------------------------------------------

    /** The build's entry that [content] is, or null where the build names none or its source does not say. */
    private fun entryFor(content: InstalledContent): BuildEntry? = if (isLocal) null else contents?.byPath?.get(content.packPath())

    private fun fileOf(content: InstalledContent): Path = content.pathIn(instanceDir)

    /** Where this file's icon is filed for the life of the process. */
    private fun storeKey(content: InstalledContent): String =
        iconKey(instanceDir.normalize().toString(), content.selectionKey(), content.sizeBytes)

    private companion object {
        const val ICON_PREFETCH_CONCURRENCY = 8
    }
}

@Composable
internal fun rememberContentTabState(instance: PackInstance): ContentTabState {
    val dataDir = packPageEngine().dataDir
    val scanner = packPageEngine().scanner
    val engine = packPageEngine()
    val updater = packPageEngine().contentUpdater
    val icons = packPageEngine().contentIcons
    val scope = rememberCoroutineScope()
    val writeScope = packPageEngine().appScope
    val state = remember(instance.id) {
        ContentTabState(
            initialInstance = instance,
            instanceDir  = instance.folderIn(dataDir),
            scanner      = scanner,
            manager      = InstanceContentManager(),
            workOf       = engine::workOf,
            running      = engine.running,
            optional     = engine.optional,
            projectIcons = engine.projectIcons,
            projectsOf   = engine::projectsOf,
            modsOf       = engine::modsOf,
            updater      = updater,
            watch        = ContentFolderWatch(),
            icons        = icons,
            scope        = scope,
            writeScope   = writeScope,
            copies       = PickedCopies.scratch(dataDir),
        )
    }
    // Keyed on the record, not on its id: the tab keeps its scan, its icons and
    // its selection across a rewrite, and only re-reads what the rewrite changed.
    LaunchedEffect(state, instance) { state.adopt(instance) }
    return state
}

// ── Pure rules (unit-tested without a scanner, a source or a disk) ──

/**
 * What a single row may do.
 *
 * [effectiveEnabled] drives both the dim and the switch: for a tracked optional
 * mod it is the pack's optional-content state, which may differ from the raw
 * on-disk `.disabled` until the files are switched. [optional] says the toggle
 * routes through the pack rather than through a rename. A required pack mod gets
 * no toggle at all -- you cannot disable what the pack mandates -- and neither does a
 * resource or shader pack, which is selected in the game. [problem] is what
 * is wrong with the mod as the pack is set, shown on the row and never acted on.
 */
internal data class ContentRowRules(
    val effectiveEnabled: Boolean,
    val showToggle: Boolean,
    val optional: Boolean,
    val canDelete: Boolean,
    val problem: EntryProblem? = null,
)

/**
 * [entry] is the build's entry for this file, and null both when the build does not
 * name it and when the pack's source does not say what its builds contain.
 * [userOwned] says the file is the player's rather than the pack's, which is the
 * caller's reading of the instance and not something derivable from the row.
 * [optionalEnabled] is the pack's optional-content state for the file, if any,
 * and [problems] what the pack's rules say is wrong with it as things are set.
 *
 * A resource or shader pack the player put there is theirs even while the
 * instance is tracked. One the pack ships has an [entry] and is not deleted from
 * here, since the next sync would only put it back.
 */
internal fun contentRowRules(
    content: InstalledContent,
    entry: BuildEntry?,
    userOwned: Boolean,
    optionalEnabled: Boolean?,
    problems: List<EntryProblem> = emptyList(),
    /**
     * The file is one the installed build names, known without its contents. What
     * locks a pack's resource or shader pack while those cannot be read: offline, or
     * a build its source retired.
     */
    packFile: Boolean = false,
): ContentRowRules {
    val freeEdit = userOwned || (content.kind != ContentKind.Mod && entry == null && !packFile)
    val optional = entry?.switchable == true
    return ContentRowRules(
        effectiveEnabled = when {
            optional      -> optionalEnabled ?: content.enabled
            entry != null -> true // required, always on
            else          -> content.enabled
        },
        showToggle = (freeEdit && content.kind == ContentKind.Mod) || optional,
        optional   = optional,
        canDelete  = freeEdit,
        problem    = problems.firstOrNull().takeIf { entry != null },
    )
}

/**
 * The section chips, the filter panel and the search box, over the scan.
 *
 * [optionalNames] and [packKeys] come from the build's contents: a caller without
 * one -- a local pack, an offline fetch that came back empty -- passes empty sets,
 * and the axes that depend on them narrow to nothing rather than lying. That is
 * why the panel offers them only where the build actually has content.
 *
 * [packKeys] holds selection keys, not names: the pack ships mods under a filename
 * and assets under a path, and two folders can carry the same file name.
 */
internal fun filterContent(
    items: List<InstalledContent>,
    query: String,
    filter: ContentFilter,
    filters: ContentFilters = ContentFilters(),
    optionalNames: Set<String> = emptySet(),
    packKeys: Set<String> = emptySet(),
    effectiveOn: (InstalledContent) -> Boolean = { it.enabled },
    nameOf: (InstalledContent) -> String = { it.displayName },
): List<InstalledContent> = items.filter { c ->
    (filter.kind == null || c.kind == filter.kind) &&
        (!filters.optionalOnly || c.fileName in optionalNames) &&
        when (filters.owner) {
            ContentOwner.Any  -> true
            ContentOwner.Pack -> c.selectionKey() in packKeys
            ContentOwner.User -> c.selectionKey() !in packKeys
        } &&
        when (filters.status) {
            ContentStatus.Any      -> true
            // The row's own reading, not the file name on disk: an optional mod the
            // pack has not switched yet is off in the record and still `.jar` in
            // the folder, and the list must agree with the switch beside it.
            ContentStatus.Enabled  -> effectiveOn(c)
            ContentStatus.Disabled -> !effectiveOn(c)
        } &&
        (
            query.isBlank() ||
                nameOf(c).contains(query, ignoreCase = true) ||
                c.fileName.contains(query, ignoreCase = true)
            )
}

/**
 * How many of [picked] belong to the pack rather than to the user: its required
 * files, and a mod it does not name. [entryOf] is the build's entry for a row.
 */
internal fun lockedCount(
    picked: List<InstalledContent>,
    userOwns: (InstalledContent) -> Boolean,
    entryOf: (InstalledContent) -> BuildEntry?,
    /** The pack's own files by selection key, known without its contents, see [contentRowRules]. */
    packFiles: Set<String> = emptySet(),
): Int = picked.count { c ->
    val entry = entryOf(c)
    val freeEdit = userOwns(c) || (c.kind != ContentKind.Mod && entry == null && c.selectionKey() !in packFiles)
    !freeEdit && entry?.switchable != true
}

/** A line for each of [updates] with the version it goes from and to, called and ordered as [nameOf] has the rows. */
internal fun updateLines(items: List<InstalledContent>, updates: Map<ContentRef, ModUpdate>, nameOf: (InstalledContent) -> String = { it.displayName }): String =
    items.sortedBy { nameOf(it).lowercase() }.mapNotNull { row ->
        updates[ContentRef(row.kind, row.fileName)]?.let { "${nameOf(row)}: " + listOfNotNull(it.installedVersion, it.versionNumber).joinToString(" → ") }
    }.joinToString("\n")

/**
 * What a row is called. A mod names itself. A resource or shader pack has no field for a name, and is called what the
 * build calls it whose file it is, [entry], or what [project] is called, the one its source knows the file as, or by its
 * file where neither says.
 */
internal fun contentName(content: InstalledContent, project: ProjectDetails?, entry: BuildEntry? = null): String =
    listOf(entry?.title, project?.title).firstOrNull { content.kind != ContentKind.Mod && !it.isNullOrBlank() } ?: content.displayName

/** The icons [build] gives its resource and shader packs, by selection key. A mod carries its own. */
internal fun iconsOf(build: BuildContents?): Map<String, ContentIconState> = buildMap {
    for (entry in build?.entries.orEmpty()) {
        val kind = kindOfDest(entry.path)?.takeIf { it != ContentKind.Mod } ?: continue
        entry.iconUrl?.takeIf { it.isNotBlank() }?.let { put(contentKey(kind, entry.fileName), ContentIconState.Url(it)) }
    }
}

/** Stable across a rescan: kind plus filename is what the row is keyed on too. */
internal fun InstalledContent.selectionKey(): String = contentKey(kind, fileName)

/** Where the row's file lies under the pack's folder while it is on, which is how a build names it. */
internal fun InstalledContent.packPath(): String = "${kind.folderName()}/$fileName"

/** The same key from parts, for matching a build's entry against a scanned row. */
internal fun contentKey(kind: ContentKind, fileName: String): String = "$kind:$fileName"

/**
 * The pack's recorded file paths as row selection keys, or null when there is no
 * record to read.
 *
 * A record names everything the pack placed, most of which -- configs, scripts,
 * the loader's own files -- has no row on this tab and is dropped here rather
 * than carried as keys nothing will ever match. Null is passed through instead of
 * collapsing to an empty set, because "the pack placed nothing here" and "nobody
 * knows what the pack placed" lead the rows to opposite conclusions.
 */
internal fun placedKeysFrom(paths: Set<String>?): Set<String>? =
    paths?.mapNotNullTo(mutableSetOf()) { path ->
        kindOfDest(path)?.let { contentKey(it, path.substringAfterLast('/')) }
    }

/** Which of this tab's folders a file of a build lands in, or null when it lands elsewhere. */
internal fun kindOfDest(dest: String): ContentKind? =
    when (dest.substringBefore('/')) {
        ContentKind.Mod.folderName()          -> ContentKind.Mod
        ContentKind.ResourcePack.folderName() -> ContentKind.ResourcePack
        ContentKind.ShaderPack.folderName()   -> ContentKind.ShaderPack
        else                              -> null
    }

internal fun sha1Of(file: Path): String {
    val md = MessageDigest.getInstance("SHA-1")
    Files.newInputStream(file).use { ins ->
        val buf = ByteArray(1 shl 16)
        while (true) {
            val n = ins.read(buf)
            if (n < 0) break
            md.update(buf, 0, n)
        }
    }
    return md.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
}
