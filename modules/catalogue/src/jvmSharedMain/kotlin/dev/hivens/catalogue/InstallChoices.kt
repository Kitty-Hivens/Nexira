package dev.hivens.catalogue

import dev.hivens.pack.mods.api.PackInstalls
import dev.hivens.pack.mods.api.PackCandidate
import dev.hivens.catalogue.api.CandidateState
import dev.hivens.catalogue.api.InstallCandidate
import dev.hivens.catalogue.api.InstallChoiceView
import dev.hivens.catalogue.api.InstallProblem
import dev.hivens.catalogue.api.InstallSubject
import dev.hivens.catalogue.api.NewPackRequest
import dev.hivens.catalogue.api.NewPackState
import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.catalogue.api.ProjectBuilds
import dev.hivens.packs.api.CreatePackRequest
import dev.hivens.packs.api.InstallStatus
import dev.hivens.packs.api.InstallView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.util.UUID

private val log = LoggerFactory.getLogger("dev.hivens.catalogue.InstallChoice")

/** How the packs module makes a pack: its commands and what it says of the packs being added. */
class PackMaking(
    val create: (CreatePackRequest) -> Unit,
    val installs: StateFlow<Map<String, InstallView>>,
    val dismiss: (key: String) -> Unit,
)

/**
 * The window's install that asks where, as [InstallChoiceView]: a project found from the
 * launcher's own search rather than from inside a pack, every pack with its answer, and
 * a pack that does not exist yet.
 *
 * One at a time per window. Every install runs on [work], the app's: closing the dialog,
 * or leaving the screen, leaves an install that has started to finish, though what it
 * came to is no longer shown once the dialog is closed.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class InstallChoices(
    /** The builds the project source with an id gives, or null where it gives none or is not brought in. */
    private val buildsOf: (source: String) -> ProjectBuilds?,
    /** What puts a project into a pack, null in a build without it, which offers no pack. */
    private val installs: PackInstalls?,
    scope: CoroutineScope,
    work: CoroutineScope,
) {
    private val serial = Dispatchers.Default.limitedParallelism(1)
    private val scope = CoroutineScope(scope.coroutineContext + serial)
    private val work = CoroutineScope(work.coroutineContext + serial)

    private val _view = MutableStateFlow<InstallChoiceView?>(null)
    val view: StateFlow<InstallChoiceView?> = _view.asStateFlow()

    /** The open choice, so an install that ends after it closed writes nothing over the next. */
    private var session: Any? = null
    private var candidates: Map<String, PackCandidate> = emptyMap()
    private var listing: List<ProjectBuild> = emptyList()

    /** The source [listing] is read from, null while nothing is. */
    private var source: ProjectBuilds? = null
    private var reading: Job? = null

    /** Opens the choice for [subject], and reads every pack's answer. */
    fun choose(subject: InstallSubject) {
        scope.launch {
            val opened = Any()
            session = opened
            candidates = emptyMap()
            listing = emptyList()
            source = null
            _view.value = InstallChoiceView(subject)
            read(opened, subject)
        }
    }

    /** Reads every pack's answer again after a read that failed. */
    fun retry() {
        scope.launch {
            val opened = session ?: return@launch
            val subject = _view.value?.subject ?: return@launch
            read(opened, subject)
        }
    }

    /** Closes the open choice. */
    fun dismiss() {
        scope.launch {
            reading?.cancel()
            session = null
            _view.value = null
        }
    }

    private fun edit(opened: Any, change: (InstallChoiceView) -> InstallChoiceView) {
        if (session !== opened) return
        _view.update { it?.let(change) }
    }

    private fun read(opened: Any, subject: InstallSubject) {
        reading?.cancel()
        val project = subject.project
        val builds = buildsOf(project.source)
        if (builds == null || installs == null) {
            // Asked of another source, the project's id would be looked up where nobody listed it.
            log.info("not offering an install of {}: the source '{}' has no builds to give", project.id, project.source)
            edit(opened) { it.copy(candidates = emptyList(), failed = false, unsupported = true) }
            return
        }
        source = builds
        edit(opened) { it.copy(candidates = null, failed = false, unsupported = false) }
        reading = scope.launch {
            try {
                val all = withContext(Dispatchers.IO) { builds.of(project.id) }
                listing = all
                val found = installs.candidates(project.id, all)
                candidates = found.associateBy { it.target.packId }
                edit(opened) { it.copy(listing = all, candidates = found.map { c -> c.toView() }) }
            } catch (e: Throwable) {
                // A bound that ran out inside the read ends it as a failure does. Only a choice that was closed or read
                // again has nobody to tell, and any other end left untold is a list that is read for ever.
                if (e is CancellationException && e !is TimeoutCancellationException) throw e
                log.warn("reading where {} could go failed", project.id, e)
                edit(opened) { it.copy(failed = true, candidates = emptyList()) }
                if (e is Error && e !is LinkageError) throw e
            }
        }
    }

    /** Installs the open choice's project into the pack [packId], where it fits. */
    fun installInto(packId: String) {
        scope.launch {
            val opened = session ?: return@launch
            val candidate = candidates[packId] ?: return@launch
            val build = candidate.build ?: return@launch
            val from = source ?: return@launch
            val into = installs ?: return@launch
            edit(opened) { it.copy(rows = it.rows + (packId to CandidateState.Working)) }
            work.launch {
                val target = candidate.target
                val state = try {
                    val outcome = withContext(Dispatchers.IO) { into.install(target, from, build) }
                    outcome.problem?.let { CandidateState.Failed(it) } ?: CandidateState.Done(outcome.missing.size)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    log.warn("installing {} into {} failed", build.projectId, target.packId, e)
                    CandidateState.Failed(InstallProblem.NotLanded)
                }
                edit(opened) { it.copy(rows = it.rows + (packId to state)) }
            }
        }
    }

    /** Makes a pack for the open choice's project as [request] says, and installs the project there. Fails where nothing makes packs, [packs] null. */
    fun installNewPack(request: NewPackRequest, packs: PackMaking?) {
        scope.launch {
            val opened = session ?: return@launch
            if (packs == null) return@launch edit(opened) { it.copy(newPack = NewPackState.Failed()) }
            val key = "create:${UUID.randomUUID()}"
            val builds = listing
            val from = source ?: return@launch edit(opened) { it.copy(newPack = NewPackState.Failed()) }
            val into = installs ?: return@launch edit(opened) { it.copy(newPack = NewPackState.Failed()) }
            edit(opened) { it.copy(newPack = NewPackState.Creating()) }
            work.launch {
                try {
                    packs.create(CreatePackRequest(key, request.name, request.mcVersion, request.loader))
                    // The pack job's progress, while it runs, for the dialog to say how far it is.
                    val progress = work.launch {
                        packs.installs.collect { all ->
                            val at = all[key]?.status as? InstallStatus.Running ?: return@collect
                            edit(opened) { it.copy(newPack = NewPackState.Creating(at.done, at.total)) }
                        }
                    }
                    val end = packs.installs.first { all -> all[key]?.status.let { it != null && it !is InstallStatus.Running } }[key]?.status
                    progress.cancel()
                    if (end !is InstallStatus.Succeeded) {
                        val failed = end as? InstallStatus.Failed
                        edit(opened) { it.copy(newPack = NewPackState.Failed(failed?.message.orEmpty(), failed?.refusedLoader)) }
                        return@launch
                    }
                    packs.dismiss(key)
                    edit(opened) { it.copy(newPack = NewPackState.Installing) }
                    val target = withContext(Dispatchers.IO) { into.targetOf(end.packId) }
                        ?: return@launch edit(opened) { it.copy(newPack = NewPackState.Failed()) }
                    val build = into.newest(target, builds)
                        ?: return@launch edit(opened) { it.copy(newPack = NewPackState.Failed()) }
                    val outcome = withContext(Dispatchers.IO) { into.install(target, from, build) }
                    edit(opened) {
                        it.copy(newPack = if (outcome.landed) NewPackState.Done(target.packId, target.name, outcome.missing.size) else NewPackState.Failed())
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    log.warn("making a pack for {} failed", request.name, e)
                    edit(opened) { it.copy(newPack = NewPackState.Failed(e.message.orEmpty())) }
                }
            }
        }
    }
}

private fun PackCandidate.toView(): InstallCandidate =
    InstallCandidate(target.packId, target.name, target.mcVersion, target.loader, verdict)
