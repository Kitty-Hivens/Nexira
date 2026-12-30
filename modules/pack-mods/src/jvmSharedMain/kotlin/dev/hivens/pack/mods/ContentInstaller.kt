package dev.hivens.pack.mods

import dev.hivens.launcher.instance.sweepContentScratch
import dev.hivens.launcher.instance.newContentScratch
import dev.hivens.launcher.instance.fetchContent
import dev.hivens.launcher.instance.requiredDependencies
import dev.hivens.launcher.instance.installable
import dev.hivens.launcher.instance.InstallableFile
import dev.hivens.pack.scan.InstanceContentScanner
import dev.hivens.pack.content.isBareFileName
import dev.hivens.pack.content.InstanceContentManager
import dev.hivens.pack.content.ContentKind
import dev.hivens.pack.content.folderName
import dev.hivens.pack.content.ContentRef
import dev.hivens.pack.content.relativePath
import dev.hivens.pack.content.PackFileRecord
import dev.hivens.catalogue.api.DependencyKind
import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.catalogue.api.ProjectBuilds
import dev.hivens.packs.api.InstanceWork
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackOrigin
import dev.hivens.manifest.flatten
import dev.hivens.packs.api.InstanceWorkRegistry
import dev.hivens.packs.api.RunningPackSource
import dev.hivens.transfer.TransferEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap

/** Where an install puts things. A pack today. A world inside one is where data packs will go. */
internal sealed interface ContentDestination {

    /** An installed pack, with what it runs, which decides what fits. */
    data class Pack(
        val instanceId: String,
        val dir: Path,
        val origin: PackOrigin,
        val mcVersion: String,
        /** The pack's loader as the catalogue names loaders, blank for none. */
        val loader: String,
        /** The loaders whose builds of a mod the pack runs, its own first. Empty for a pack that runs none. */
        val runs: List<String>,
        /**
         * The files the pack itself placed, by path, where the pack's record says so. Null where the instance keeps a record of
         * its own on disk instead, or none at all.
         */
        val packFiles: Set<String>? = null,
        /** Whether the pack's source holds `mods/` to its build, so that a mod of the player's would not stay. */
        val keepsMods: Boolean = false,
    ) : ContentDestination {
        companion object {
            /**
             * The pack [instance] as a destination, its files under [instancesDir]. [buildsFor] answers the loaders whose
             * builds a loader runs on a Minecraft version, which is the loader's to state, and [keepsMods] whether a source
             * holds `mods/` to its build, which is the source's.
             */
            fun of(instance: PackInstance, instancesDir: Path, keepsMods: (PackOrigin) -> Boolean, buildsFor: (loader: String, mcVersion: String) -> List<String>): Pack {
                val mcVersion = instance.cachedManifest?.minecraftVersion.orEmpty()
                val loader = instance.cachedManifest?.loaderName
                    ?.takeIf { it.isNotBlank() && !it.equals("vanilla", ignoreCase = true) }
                    ?.lowercase()
                    .orEmpty()
                return Pack(
                    instanceId = instance.id,
                    dir = instancesDir.resolve(instance.instanceDirName),
                    origin = instance.packRef.origin,
                    mcVersion = mcVersion,
                    loader = loader,
                    runs = buildsFor(loader, mcVersion),
                    packFiles = instance.installedManifest?.flatten()?.keys,
                    keepsMods = keepsMods(instance.packRef.origin),
                )
            }
        }
    }
}

/**
 * Puts a build of a project into a pack, together with what it cannot run without.
 * The build and everything behind it come from one source, the one that found the
 * project, which each call is handed.
 *
 * An install is planned in full before a byte is written and then applied as one
 * piece of work on the instance. The plan says what goes where and names every
 * project it leaves out and why, so a screen can show the reasons instead of a
 * bare count. Applying it is the part that touches the folders, and it runs with
 * the instance marked busy, so no game starts over a half-installed mod. While its
 * game is running only resource and shader packs go in: the game reads those folders
 * when its own list of them is opened, and `mods/` once, as it starts.
 *
 * Each file is downloaded beside its folder and checked against the hash its
 * source published before it is put in place. Another build of a project the
 * pack already has replaces it rather than landing beside it, and keeps it on or
 * off as it was. A file with the very bytes the build publishes is already
 * installed, whatever it is called.
 *
 * What a pack takes is decided by where it came from. A pack of the player's own
 * takes anything. A pack whose source holds `mods/` to its build takes resource and
 * shader packs only: a mod the build does not name is deleted before a launch. Another
 * tracked pack takes the player's files only when it keeps a record of its own,
 * since an update retires what the record names and nothing else.
 */
internal class ContentInstaller(
    private val transfers: TransferEngine,
    private val index: InstalledIndex,
    private val manager: InstanceContentManager,
    private val work: InstanceWorkRegistry,
    private val running: RunningPackSource,
) {
    private val log = LoggerFactory.getLogger(ContentInstaller::class.java)

    /** One installs per instance at a time. A second click waits its turn instead of racing the first for a name. */
    private val turns = ConcurrentHashMap<String, Mutex>()

    /** Reads a downloaded jar's own mod ids. No cache: a scratch file is not a row anyone lists. */
    private val probe = InstanceContentScanner()

    /** A file to fetch and where it goes. [replaces] is the file of the same project it takes the place of. */
    data class Step(
        val version: ProjectBuild,
        /** The file of it that is fetched. */
        val file: InstallableFile,
        val kind: ContentKind,
        val replaces: InstalledIndex.Entry?,
        /** The build that was asked for, rather than one pulled in behind it. */
        val head: Boolean,
    ) {
        val fileName: String get() = file.filename
        val projectId: String get() = version.projectId
    }

    /** A project the install leaves out, and why. */
    sealed interface Skip {
        val projectId: String?

        /** A dependency the pack already carries. Kept as it is, whatever build. */
        data class Present(override val projectId: String) : Skip

        /** The very build asked for is already in the pack. */
        data class AlreadyInstalled(override val projectId: String, val ref: ContentRef) : Skip

        /** A required dependency with no build that runs on this pack. */
        data class NoBuild(override val projectId: String?) : Skip

        /** A dependency the source could not be asked about. */
        data class LookupFailed(override val projectId: String?) : Skip

        /** A build that has no place in a pack, see [PlacementRefusal]. */
        data class NotPlaceable(override val projectId: String, val reason: PlacementRefusal) : Skip

        /** A build of a kind this pack does not take from the player. */
        data class NotAllowed(override val projectId: String, val kind: ContentKind) : Skip

        /** Another file already holds the name, or the name is not a plain file name. */
        data class NameTaken(override val projectId: String, val fileName: String) : Skip

        /** The download or the move did not go through. */
        data class Failed(override val projectId: String, val fileName: String) : Skip

        /** Not tried, because the build that was asked for did not land. */
        data class NotAttempted(override val projectId: String) : Skip

        /**
         * A required dependency deeper than the walk goes. Named rather than left
         * out, so a chain longer than [MAX_DEPTH] reads as missing something and
         * not as complete.
         */
        data class TooDeep(override val projectId: String) : Skip

        /**
         * The file the build would replace is one the pack put there. An update of
         * the pack puts its own file back and leaves the replacement beside it, so
         * the pack would hold two builds of one mod.
         */
        data class PackOwned(override val projectId: String, val ref: ContentRef) : Skip

        /**
         * A required dependency the pack carries only switched off, at [ref]. Counted
         * as present, the mod went in beside a library no loader reads and failed at
         * launch with nothing said. It is left as the player set it and named, since
         * turning it on is their call.
         */
        data class SwitchedOff(override val projectId: String?, val ref: ContentRef) : Skip
    }

    /** What an install will do: the files in order, head first, and what it leaves out. */
    data class Plan(
        val destination: ContentDestination.Pack,
        val steps: List<Step>,
        val skipped: List<Skip>,
        /** Projects the pack carried when the plan was made. */
        val present: Set<String>,
        /**
         * Every mod id the pack's files put in the game, lowercased, to a file that
         * provides it, one that is on where there is one. What a downloaded dependency
         * is held to before it is placed, see [apply].
         */
        val providers: Map<String, ContentRef> = emptyMap(),
        /** The mod ids among [providers] that only a switched-off file provides. */
        val providedOff: Set<String> = emptySet(),
    ) {
        /** Whether it puts a file into `mods/` or takes one out. */
        val touchesMods: Boolean get() = steps.any { it.kind == ContentKind.Mod || it.replaces?.ref?.kind == ContentKind.Mod }
    }

    /** One file that landed. */
    data class Landed(val projectId: String, val ref: ContentRef)

    /** Why an install did not run at all. */
    sealed interface Refusal {
        data object GameRunning : Refusal
        data class Busy(val work: InstanceWork) : Refusal
    }

    sealed interface Result {
        /** It ran. [present] is every project the pack carries afterwards. */
        data class Done(
            val landed: List<Landed>,
            val skipped: List<Skip>,
            val present: Set<String>,
        ) : Result

        data class Refused(val reason: Refusal) : Result
    }

    /**
     * Install [head], a build of [source], into [destination] with its required
     * dependencies, walked [depth] levels down.
     *
     * Refused while other work rewrites the pack, and while its game runs where the
     * install touches a mod, one pulled in as a dependency included. Another install
     * is not a reason: it is waited for. The running game is asked about once this
     * install is marked, which closes the window in which a launch could be accepted
     * between the two, and before anything is asked of the source for a mod.
     */
    suspend fun install(destination: ContentDestination.Pack, source: ProjectBuilds, head: ProjectBuild, depth: Int = MAX_DEPTH): Result {
        val id = destination.instanceId
        fun playing() = running.runningPackInstanceId.value == id
        val placed = head.placementIn(destination.runs)
        if (placed is Placement.Into && placed.kind == ContentKind.Mod && playing()) return Result.Refused(Refusal.GameRunning)
        val mark = when (val c = work.claim(id, InstanceWork.ContentInstall, alongside = setOf(InstanceWork.ContentInstall))) {
            is InstanceWorkRegistry.Claim.Held -> c.mark
            is InstanceWorkRegistry.Claim.Taken -> return Result.Refused(Refusal.Busy(c.by))
        }
        try {
            return turns.computeIfAbsent(id) { Mutex() }.withLock {
                val plan = plan(destination, source, head, depth)
                if (plan.touchesMods && playing()) Result.Refused(Refusal.GameRunning) else apply(plan)
            }
        } finally {
            mark.release()
        }
    }

    /**
     * What installing [head] into [destination] would do, read from the pack as it
     * is now. Touches no file.
     *
     * The walk is breadth first and bounded: a dependency graph is a graph, two
     * mods can want the same API, and a malformed one can point at itself. A pin
     * names the build of a dependency the author made theirs against, and it is
     * taken over the newest. Only required dependencies are followed: an optional
     * one is the author's suggestion, not an instruction.
     */
    suspend fun plan(destination: ContentDestination.Pack, source: ProjectBuilds, head: ProjectBuild, depth: Int = MAX_DEPTH): Plan {
        val snapshot = index.read(destination.dir, source)
        // A folder the source could not identify cannot say which of its files is
        // another build of what is about to be installed, and guessing "none" is how
        // a pack ends up with two jars of one mod and does not start.
        if (!snapshot.complete) {
            return Plan(destination, emptyList(), listOf(Skip.LookupFailed(head.projectId)), snapshot.projects)
        }
        val recorded = withContext(Dispatchers.IO) { PackFileRecord.placedIn(destination.dir) }
        val keepsRecord = recorded != null
        // Some packs name their files in the installed build rather than in a
        // record on disk, and a resource pack one ships comes back on its next sync
        // or repair however it was replaced.
        val packFiles = destination.packFiles ?: recorded
        // A dependency is present when a file of it is on. One only switched off is
        // named rather than counted: the loader reads none of it.
        val present = snapshot.entries.filter { it.enabled }.mapNotNullTo(HashSet()) { it.projectId }
        val switchedOff = snapshot.entries
            .filter { !it.enabled && it.projectId != null && it.projectId !in present }
            .associateBy { it.projectId!! }
        val planned = mutableSetOf<String>()
        val steps = mutableListOf<Step>()
        val skipped = mutableListOf<Skip>()
        val seen = mutableSetOf<String>()

        var frontier = listOf(head)
        var level = 0
        while (frontier.isNotEmpty() && level <= depth) {
            val next = mutableListOf<ProjectBuild>()
            for (v in frontier) {
                if (!seen.add(v.id)) continue
                val isHead = level == 0
                if (!isHead && (v.projectId in present || v.projectId in planned)) {
                    skipped += Skip.Present(v.projectId)
                    continue
                }
                val placement = v.placementIn(destination.runs)
                if (placement is Placement.Refused) {
                    skipped += Skip.NotPlaceable(v.projectId, placement.reason)
                    continue
                }
                val kind = (placement as Placement.Into).kind
                if (!destination.takesFromPlayer(kind, keepsRecord)) {
                    skipped += Skip.NotAllowed(v.projectId, kind)
                    continue
                }
                val file = v.installable
                if (file == null) {
                    skipped += Skip.NoBuild(v.projectId)
                    continue
                }
                val same = snapshot.withSha1(file.sha1)
                if (same != null && !isHead && !same.enabled) {
                    skipped += Skip.SwitchedOff(v.projectId, same.ref)
                    continue
                }
                if (same != null) {
                    // Already there, under whatever name. Its dependencies are still
                    // walked: a mod put in by hand often came without them.
                    if (isHead) skipped += Skip.AlreadyInstalled(v.projectId, same.ref) else skipped += Skip.Present(v.projectId)
                    present += v.projectId
                } else {
                    val replaces = if (isHead) snapshot.of(v.projectId).firstOrNull() else null
                    if (replaces != null && packFiles != null && replaces.ref.relativePath() in packFiles) {
                        skipped += Skip.PackOwned(v.projectId, replaces.ref)
                        continue
                    }
                    val holder = snapshot.at(ContentRef(kind, file.filename))
                    if (!isBareFileName(file.filename) || (holder != null && holder != replaces)) {
                        skipped += Skip.NameTaken(v.projectId, file.filename)
                        continue
                    }
                    steps += Step(v, file, kind, replaces, isHead)
                    planned += v.projectId
                }
                for (dep in v.dependencies) {
                    val id = dep.projectId ?: continue
                    if (dep.kind != DependencyKind.Required) continue
                    val off = switchedOff[id]
                    when {
                        id in present || id in planned -> skipped += Skip.Present(id)
                        off != null -> skipped += Skip.SwitchedOff(id, off.ref)
                    }
                }
                for (dep in requiredDependencies(v, present + planned + switchedOff.keys)) {
                    // The last level follows nothing further, so what it needs is
                    // named here instead of being asked about and then dropped.
                    if (level == depth) {
                        dep.projectId?.let { skipped += Skip.TooDeep(it) }
                        continue
                    }
                    when (val r = resolveDependency(source, dep.buildId, dep.projectId, destination)) {
                        is Resolved.Build -> next += r.version
                        Resolved.None -> skipped += Skip.NoBuild(dep.projectId)
                        Resolved.Unreachable -> skipped += Skip.LookupFailed(dep.projectId)
                    }
                }
            }
            frontier = next
            level++
        }
        val providers = HashMap<String, ContentRef>()
        for (e in snapshot.entries.sortedByDescending { it.enabled }) for (id in e.provides) providers.putIfAbsent(id, e.ref)
        val providedOn = snapshot.entries.filter { it.enabled }.flatMapTo(HashSet()) { it.provides }
        return Plan(
            destination, steps, skipped.distinct(), snapshot.projects,
            providers = providers,
            providedOff = providers.keys - providedOn,
        )
    }

    private sealed interface Resolved {
        data class Build(val version: ProjectBuild) : Resolved
        data object None : Resolved
        data object Unreachable : Resolved
    }

    private suspend fun resolveDependency(source: ProjectBuilds, buildId: String?, projectId: String?, destination: ContentDestination.Pack): Resolved = try {
        val v = when {
            buildId != null && projectId != null -> source.build(projectId, buildId)
            projectId != null -> chooseBuild(source.of(projectId), destination.mcVersion, destination.runs)
            else -> null
        }
        if (v == null) Resolved.None else Resolved.Build(v)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log.warn("resolving dependency {}/{} failed: {}", projectId, buildId, e.message)
        Resolved.Unreachable
    }

    /**
     * Carry out [plan]: each file fetched to scratch, checked, and put in place,
     * the head first. When the head does not land, nothing behind it is tried: a
     * pack holding a mod's dependencies without the mod is not what was asked for.
     */
    private suspend fun apply(plan: Plan): Result.Done {
        val dir = plan.destination.dir
        sweepContentScratch(dir, plan.steps.map { it.kind }.distinct())
        val landed = mutableListOf<Landed>()
        val skipped = plan.skipped.toMutableList()
        for ((i, step) in plan.steps.withIndex()) {
            when (val put = fetchAndPut(dir, step, plan)) {
                Put.Landed -> landed += Landed(step.projectId, ContentRef(step.kind, step.fileName))
                is Put.AlreadyProvided -> skipped += put.skip
                Put.Failed -> {
                    skipped += Skip.Failed(step.projectId, step.fileName)
                    if (step.head) {
                        plan.steps.drop(i + 1).forEach { skipped += Skip.NotAttempted(it.projectId) }
                        break
                    }
                }
            }
        }
        val present = plan.present + landed.map { it.projectId } +
            skipped.filterIsInstance<Skip.AlreadyInstalled>().map { it.projectId }
        // A dependency named from one branch of the walk can land from another, the
        // same level reaching it twice, and what landed is not left out.
        val landedIds = landed.mapTo(HashSet()) { it.projectId }
        return Result.Done(landed, skipped.filterNot { it.projectId in landedIds }, present)
    }

    /** What one step came to. */
    private sealed interface Put {
        data object Landed : Put
        data object Failed : Put

        /** A dependency whose mod is already in the pack under another file, see [fetchAndPut]. */
        data class AlreadyProvided(val skip: Skip) : Put
    }

    /**
     * Fetches [step] to scratch and puts it in place.
     *
     * A dependency is held to the mod ids the pack's files already put in the game
     * first. A source identifies a file by its bytes, so the same library built
     * elsewhere, a CurseForge copy or one put in by hand, read as absent, and a
     * second copy went in beside it. Two files of one mod id and the loader refuses
     * to start. The build asked for is not held to this: replacing what is there is
     * what was asked.
     */
    private suspend fun fetchAndPut(dir: Path, step: Step, plan: Plan): Put {
        // Inside the try: a folder that cannot take a scratch file (a full disk, a
        // file where the folder should be) is this step failing, and thrown out of
        // here it took the steps that had already landed out of the answer.
        var scratch: Path? = null
        return try {
            scratch = newContentScratch(dir.resolve(step.kind.folderName()))
            transfers.fetchContent(step.file.url, scratch, step.file.sha1)
            if (!step.head && step.kind == ContentKind.Mod) {
                val own = withContext(Dispatchers.IO) { probe.ownModIds(scratch) }
                val id = own.firstOrNull { it in plan.providers }
                if (id != null) {
                    withContext(Dispatchers.IO) { runCatching { Files.deleteIfExists(scratch) } }
                    val by = plan.providers.getValue(id)
                    log.info("not installing {}: {} already puts mod {} in the game", step.fileName, by.fileName, id)
                    return Put.AlreadyProvided(
                        if (id in plan.providedOff) Skip.SwitchedOff(step.projectId, by) else Skip.Present(step.projectId),
                    )
                }
            }
            val old = step.replaces
            val placed = when {
                old != null && old.ref.kind == step.kind ->
                    manager.replace(dir, step.kind, old.ref.fileName, scratch, step.fileName, enabled = old.enabled)
                else -> {
                    // A different folder: a build the old installer put in mods/
                    // whatever it was. The new file goes where it belongs and the
                    // old one goes once it has.
                    val placed = manager.place(dir, step.kind, scratch, step.fileName, enabled = old?.enabled ?: true)
                    if (placed && old != null) manager.delete(dir, old.ref.kind, old.ref.fileName)
                    placed
                }
            }
            if (placed) Put.Landed else Put.Failed
        } catch (e: CancellationException) {
            scratch?.let { s -> withContext(NonCancellable + Dispatchers.IO) { runCatching { Files.deleteIfExists(s) } } }
            throw e
        } catch (e: Exception) {
            log.warn("installing {} failed: {}", step.fileName, e.message)
            scratch?.let { s -> withContext(Dispatchers.IO) { runCatching { Files.deleteIfExists(s) } } }
            Put.Failed
        }
    }

    companion object {
        /**
         * How deep the walk goes. Three levels covers a mod wanting an API that
         * wants a core library. Past that a pack is describing something other
         * than a dependency chain.
         */
        const val MAX_DEPTH = 3
    }
}

/**
 * Whether the pack takes a file of [kind] from the player.
 * [keepsRecord] is whether the instance has a record of what its pack placed. See
 * [ContentInstaller] for why.
 */
internal fun ContentDestination.Pack.takesFromPlayer(kind: ContentKind, keepsRecord: Boolean): Boolean = when {
    origin == PackOrigin.Local -> true
    keepsMods -> kind != ContentKind.Mod
    else -> keepsRecord
}
