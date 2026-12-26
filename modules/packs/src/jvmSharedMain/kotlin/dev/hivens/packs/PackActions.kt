package dev.hivens.packs

import dev.hivens.accounts.sessions.api.LaunchIdentity
import dev.hivens.launcher.PackImportService
import dev.hivens.launcher.imports.LocalPackCreator
import dev.hivens.packs.instance.GameRunningException
import dev.hivens.packs.instance.InstanceBusyException
import dev.hivens.packs.sources.SourceCannotException
import dev.hivens.packs.sources.SourceMissingException
import dev.hivens.packs.sources.SourceWorks
import dev.hivens.packs.launches.LaunchNotices
import dev.hivens.packs.api.CreatePackRequest
import dev.hivens.packs.api.ImportPackRequest
import dev.hivens.packs.api.OperationStatus
import dev.hivens.packs.api.PackArchive
import dev.hivens.packs.api.PackOperationKind
import dev.hivens.packs.api.PackRepository
import dev.hivens.core.api.interfaces.ISettingsService
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackKeys
import dev.hivens.accounts.provider.api.SessionData
import dev.hivens.launch.LaunchState
import dev.hivens.packs.update.PackUpdateStatusHub
import dev.hivens.packs.api.PackUpdateView
import dev.hivens.packs.api.PackUpdater
import dev.hivens.packs.api.SourceBuild
import dev.hivens.packs.api.SourceOperation
import dev.hivens.packs.api.UpdateCheck
import dev.hivens.packs.api.UpdateOutcome
import dev.hivens.packs.instance.PackInstanceService
import dev.hivens.packs.instance.PackInstanceService.DeleteOutcome
import dev.hivens.launch.LauncherController
import dev.hivens.packs.sources.SourceStatus
import dev.hivens.packs.api.ReattachConfirmation
import dev.hivens.packs.api.ReattachPreviewStaleException
import dev.hivens.filepicker.api.PickedCopies
import dev.hivens.filepicker.api.PickedFile
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger("PackActions")

/**
 * What the module does to packs, as the pack commands ask for it.
 *
 * One seam over the launcher's controller and its install, operation and instance
 * services, so a command reads the same whatever is behind it and a test can stand
 * a fake in for all of them.
 */
interface PackActions {
    /** What the one launch the launcher runs at a time is doing. */
    val launchState: StateFlow<LaunchState>

    /** Every install there is, running or finished and not yet dismissed, by its key. */
    val installs: StateFlow<Map<String, InstallSnapshot>>

    /** Starts [pack]'s game as [session]. False when the launcher refused, another launch being under way. */
    fun launch(session: SessionData, pack: PackInstance): Boolean

    /** Asks the game of the pack [packId] to end. */
    fun stop(packId: String)

    /** Installs a build of a source's pack, or does nothing when it is already being installed. */
    fun install(build: SourceBuild)

    /** Makes a pack from nothing, or does nothing while one under the same key is being made. */
    fun create(request: CreatePackRequest)

    /** Installs a pack out of a file, or does nothing while one under the same key is. */
    fun import(request: ImportPackRequest)

    /** Forgets a finished install. */
    fun dismissInstall(key: String)

    /** Stops a running install and removes what it had written. */
    fun cancelInstall(key: String)

    /** Moves [pack] to its latest build, or does nothing when other work on it is under way. */
    fun update(pack: PackInstance)

    /** Moves [pack] to the build [build] of its source, or does nothing when other work on it is under way. */
    fun switchTo(pack: PackInstance, build: String)

    /** Puts [pack] back as the snapshot [snapshotId] has it, or does nothing when other work on it is under way. */
    fun rollback(pack: PackInstance, snapshotId: String)

    /** Puts the files of [pack] right against its build. A source that cannot is the operation's outcome. */
    fun repair(pack: PackInstance)

    /** Makes [pack] its player's own, and says how it went. */
    suspend fun detach(pack: PackInstance): OperationStatus

    /** Asks the source of [pack] for another build and tells the updates what it learned. A failure is thrown. */
    suspend fun check(pack: PackInstance)

    /** Forgets the ended operation of the operation service on the pack [packId]. */
    fun dismissOperation(packId: String)

    /** Deletes [pack] and its files, or leaves it when its game is running or other work on it is under way, and says which. */
    suspend fun delete(pack: PackInstance): DeleteOutcome

    /**
     * Puts the detached [pack] back on its source's build as the preview [confirmed]
     * described, or does nothing when it was never detached or other work on it is
     * under way. A pack that no longer measures as the preview said, or whose source is
     * not loaded or cannot reattach, is refused and left as it was, and the refusal is the
     * operation's outcome.
     */
    fun reattach(pack: PackInstance, confirmed: ReattachConfirmation)
}

/** [PackActions] over the launcher's own services. */
class LauncherPackActions(
    private val controller: LauncherController,
    private val installService: PackInstallService,
    private val operations: PackOperationService,
    private val updater: PackUpdater,
    private val hub: PackUpdateStatusHub,
    private val instances: PackInstanceService,
    private val packs: PackRepository,
    private val sources: SourceWorks,
    private val creator: LocalPackCreator,
    private val imports: PackImportService,
    /** Hears of each launch that was taken. */
    private val launched: (PackInstance) -> Unit,
    /** Where a file without a path is copied for its import. */
    private val copies: PickedCopies,
) : PackActions {

    override val launchState: StateFlow<LaunchState> get() = controller.state

    override val installs: StateFlow<Map<String, InstallSnapshot>> get() = installService.installs

    override fun launch(session: SessionData, pack: PackInstance): Boolean {
        val started = controller.launchPackInstance(session, pack)
        if (started) launched(pack)
        return started
    }

    override fun stop(packId: String) = controller.abort(packId)

    override fun install(build: SourceBuild) {
        val _ = installService.start(build)
    }

    override fun create(request: CreatePackRequest) {
        val _ = installService.run(key = request.key, title = request.name) { reserve, progress ->
            creator.create(request.name, request.gameVersion, request.loader, request.loaderVersion, reserve, progress)
        }
    }

    override fun import(request: ImportPackRequest) {
        val archive = request.archive
        val _ = installService.run(key = request.key, title = archive.name) { reserve, progress ->
            val local = copies.onDisk(listOf(PickedArchive(archive)))
            try {
                val file = local.paths.firstOrNull() ?: throw IOException("${archive.name} could not be read")
                imports.import(file, reserve, progress)
            } finally {
                local.discard()
            }
        }
    }

    override fun dismissInstall(key: String) = installService.dismiss(key)

    override fun cancelInstall(key: String) {
        installService.cancel(key)
    }

    override fun update(pack: PackInstance) {
        val _ = operations.startUpdate(pack, updater, hub)
    }

    override fun switchTo(pack: PackInstance, build: String) {
        val _ = operations.startUpdate(pack, updater, hub, build)
    }

    override fun rollback(pack: PackInstance, snapshotId: String) {
        val _ = operations.start(pack, PackOperationKind.Update) { _ ->
            val restored = updater.rollback(packs.get(pack.id) ?: pack, snapshotId)
            hub.forget(pack.id)
            OperationStatus.Done(restored.installedVersion ?: snapshotId)
        }
    }

    override fun repair(pack: PackInstance) {
        val origin = pack.packRef.origin
        val _ = operations.start(pack, PackOperationKind.Repair) { progress ->
            val repairer = when (val status = sources.status(origin)) {
                is SourceStatus.Loaded -> status.work.repairer
                is SourceStatus.Missing -> throw SourceMissingException(origin)
                SourceStatus.None -> null
            } ?: throw SourceCannotException(origin, SourceOperation.Repair)
            val report = repairer.repair(pack) { done, total, path -> progress(done, total, path.substringAfterLast('/')) }
            OperationStatus.Repaired(report.checked, report.repaired, report.failed)
        }
    }

    override suspend fun detach(pack: PackInstance): OperationStatus = try {
        val _ = instances.detachToLocal(pack)
        hub.forget(pack.id)
        OperationStatus.Done()
    } catch (e: InstanceBusyException) {
        OperationStatus.Refused(e.work)
    }

    override suspend fun check(pack: PackInstance) {
        // Asked for by the player, so past the cache: a minutes-old answer to "check now" is no check.
        when (val found = updater.checkForUpdate(pack, forceRefresh = true)) {
            UpdateCheck.UpToDate -> hub.report(pack.id, PackUpdateView.UpToDate)
            is UpdateCheck.Available ->
                hub.report(pack.id, PackUpdateView.Pending(found.toVersion, found.direction, found.compat, plan = found.plan))
        }
    }

    override fun dismissOperation(packId: String) = operations.dismiss(packId)

    override suspend fun delete(pack: PackInstance): DeleteOutcome {
        val outcome = instances.deleteCompletely(pack)
        if (outcome != DeleteOutcome.Deleted) log.info("Pack {} was not deleted: {}", pack.id, outcome)
        return outcome
    }

    override fun reattach(pack: PackInstance, confirmed: ReattachConfirmation) {
        // One detached from a source that cannot be asked, its module not loaded or no
        // reattacher in its work, is refused by the reattach itself, and the operation's
        // outcome says which.
        val source = instances.reattachStatus(pack)
        if (source == null || source == SourceStatus.None) {
            log.info("Pack {} was not detached from a source that can take it back", pack.id)
            return
        }
        val _ = operations.startReattach(pack, instances, confirmed, hub)
    }
}

/** [archive] as the window's picker hands a file over, which is what puts one on the disk. */
private class PickedArchive(private val archive: PackArchive) : PickedFile {
    override val name: String get() = archive.name
    override val extension: String get() = archive.name.substringAfterLast('.', "")
    override val path: String? get() = archive.path
    override fun openStream(): InputStream = archive.openStream()
}

/**
 * Starts moving [pack] to [build], its source's latest where null, as an operation of this service, which
 * owns it for as long as it takes, so closing whatever started it does not cancel
 * it. False when the service refused, other work on the pack being under way.
 *
 * The badges that show a waiting update are told from inside the operation rather
 * than by whoever started it, so they agree with the files whether or not that
 * surface is still open.
 */
fun PackOperationService.startUpdate(pack: PackInstance, updater: PackUpdater, hub: PackUpdateStatusHub, build: String? = null): Boolean {
    val current = build ?: pack.installedVersion ?: "?"
    return start(pack, PackOperationKind.Update) { progress ->
        val outcome = updater.applyUpdate(pack, build) { c, t, p ->
            progress(c, t, p.substringAfterLast('/'))
        }
        // The latest was asked for and is in. A build picked by hand says nothing of the latest.
        if (build == null) hub.report(pack.id, PackUpdateView.UpToDate) else hub.forget(pack.id)
        OperationStatus.Done((outcome as? UpdateOutcome.Applied)?.toVersion ?: current)
    }
}

/**
 * Starts putting the detached [pack] back on its source as an operation of this
 * service, so its progress and outcome read like an update's wherever the pack is
 * shown, and closing whatever started it does not cancel it. [confirmed] is the
 * preview the player agreed to. False when the service refused, other work on the
 * pack being under way.
 */
fun PackOperationService.startReattach(pack: PackInstance, instances: PackInstanceService, confirmed: ReattachConfirmation, hub: PackUpdateStatusHub): Boolean =
    start(pack, PackOperationKind.Reattach) { progress ->
        try {
            val back = instances.reattach(pack, confirmed) { c, t, p -> progress(c, t, p.substringAfterLast('/')) }
            hub.forget(pack.id)
            OperationStatus.Done(back.installedVersion ?: confirmed.build)
        } catch (_: ReattachPreviewStaleException) {
            OperationStatus.PreviewStale
        } catch (_: GameRunningException) {
            OperationStatus.GameRunning
        }
    }

/**
 * Starts the game of the pack [packId] as [identity] says, or as the offline name the
 * person chose when nobody is signed in, the way Play on a pack always did. Where no
 * accounts module is brought in, nobody is ever signed in. The
 * offline name is read at the press rather than taken from whatever was drawn, since
 * what the game runs as cannot lag behind the settings. With no identity at all
 * nothing starts, and a notice leads to the sign-in. A pack that is not
 * installed fails the way any launch does: logged and told to the person.
 *
 * Pressed while the startup sign-in is still finding out who the launcher is, the
 * launch is refused, as the launcher's own Play control refuses it while it reads
 * "signing in". Started at once it ran under the offline name in front of a stored
 * account a moment from signing in. A launch is not kept waiting either: nothing
 * would show that one is pending, and a sign-in that never settles would hold it
 * for good.
 *
 * A launch that starts takes back the notice that this pack was not installed.
 */
internal fun launchPack(
    packId: String,
    identity: LaunchIdentity,
    packs: PackRepository,
    actions: PackActions,
    settings: ISettingsService,
    named: (String) -> SessionData?,
    notices: LaunchNotices,
    scope: CoroutineScope,
) {
    val pack = packs.observe().value.firstOrNull { it.id == packId }
    if (pack == null) {
        log.error("Asked to launch pack {}, which is not installed", packId)
        notices.missing(packId)
        return
    }
    when (identity) {
        is LaunchIdentity.SignedIn -> {
            if (actions.launch(identity.session, pack)) notices.found(packId)
        }
        LaunchIdentity.Resolving -> log.info("Not launching pack {}: the launcher is still signing in", packId)
        LaunchIdentity.Nobody -> scope.launch {
            val name = withContext(Dispatchers.IO) { settings.getSettings().offlinePlayerName }
            val played = name?.takeIf { it.isNotBlank() }?.let(named)
            if (played == null) {
                notices.nobody(pack)
                return@launch
            }
            if (actions.launch(played, pack)) notices.found(packId)
        }
    }
}

/** The name a pack is played under without an account: the one the person chose, or the signed in account's. */
internal fun offlineName(identity: LaunchIdentity, settings: ISettingsService): String? =
    listOf(settings.getSettings().offlinePlayerName, (identity as? LaunchIdentity.SignedIn)?.session?.playerName).firstOrNull { !it.isNullOrBlank() }

/** Starts the game of the pack [packId] as [PackKeys.PlayOffline] says. */
internal fun playOffline(
    packId: String,
    identity: LaunchIdentity,
    packs: PackRepository,
    actions: PackActions,
    settings: ISettingsService,
    named: (String) -> SessionData?,
    scope: CoroutineScope,
) {
    val pack = installed(packId, packs) ?: return
    scope.launch {
        val name = withContext(Dispatchers.IO) { offlineName(identity, settings) }
        val played = name?.let(named)
        if (played == null) log.info("Not launching pack {} offline: there is no name to play under", packId)
        else actions.launch(played, pack)
    }
}

/**
 * Runs [work] on the pack [packId] on [scope] as an operation of [kind] the operation service does not run, and tells
 * [outcomes] how it went. A pack that is not installed is left alone.
 */
internal fun runOn(
    packId: String,
    kind: PackOperationKind,
    packs: PackRepository,
    outcomes: PackOutcomes,
    scope: CoroutineScope,
    work: suspend (PackInstance) -> OperationStatus,
) {
    val pack = installed(packId, packs) ?: return
    val shown = outcomes.started(packId, kind)
    scope.launch {
        val status = try {
            work(pack)
        } catch (e: CancellationException) {
            outcomes.ended(packId, shown, OperationStatus.Cancelled)
            throw e
        } catch (e: Exception) {
            log.warn("{} of pack {} failed", kind, packId, e)
            OperationStatus.Failed(e.message ?: e.javaClass.simpleName)
        }
        outcomes.ended(packId, shown, status)
    }
}

internal fun installed(packId: String, packs: PackRepository): PackInstance? = packs.observe().value.firstOrNull { it.id == packId }
