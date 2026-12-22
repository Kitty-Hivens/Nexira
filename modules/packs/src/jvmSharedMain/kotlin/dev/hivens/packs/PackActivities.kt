package dev.hivens.packs

import dev.hivens.activity.api.ActivityAction
import dev.hivens.activity.api.ActivityCall
import dev.hivens.activity.api.ActivityKind
import dev.hivens.activity.api.ActivityPhase
import dev.hivens.activity.api.ActivityReport
import dev.hivens.activity.api.ActivitySource
import dev.hivens.core.update.PackUpdateStatus
import dev.hivens.launch.api.LaunchView
import dev.hivens.launcher.InstallPhase
import dev.hivens.launcher.InstallSnapshot
import dev.hivens.launcher.PackOperation
import dev.hivens.launcher.PackOperationKind
import dev.hivens.launcher.PackOperationPhase
import dev.hivens.launcher.instance.InstanceContentUpdater
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackKeys
import dev.hivens.packs.api.PackLaunch
import dev.hivens.scope.SourceKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** The work on packs, as this module tells it to whatever keeps the list of what the launcher is doing. */
internal object PackActivitySource : ActivitySource {
    override val id: String = "packs.activities"
    override val label: String = "packs.name"
    override val key: SourceKey<List<ActivityReport>> = SourceKey("packs.activities")
}

/** Everything that says where work on a pack stands. */
internal class PackWork(
    val installs: StateFlow<Map<String, InstallSnapshot>>,
    /** Updates, repairs and reattaches somebody asked for, by pack id. */
    val operations: StateFlow<Map<String, PackOperation>>,
    /** What the background updater last did to each pack, by pack id. */
    val updates: StateFlow<Map<String, PackUpdateStatus>>,
    /** Batches of updates to a pack's own files, by the pack's folder. */
    val content: StateFlow<Map<String, InstanceContentUpdater.Run>>,
    /** Where the launch of each pack stands, by pack id. */
    val launches: StateFlow<Map<String, PackLaunch>>,
    /** The one launch under way, which says how far its files are. */
    val launch: Flow<LaunchView>,
    val packs: StateFlow<List<PackInstance>>,
    /** The picture of a pack, where it has one. */
    val iconOf: (PackInstance) -> String? = PackInstance::iconUrl,
)

/** [work] as one list of activities, following it on [scope]. */
internal fun packActivities(work: PackWork, scope: CoroutineScope): StateFlow<List<ActivityReport>> {
    val parts: List<Flow<List<ActivityReport>>> = listOf(
        work.installs.map { all -> all.values.map(::installed) },
        combine(work.operations, work.packs) { all, packs -> all.values.mapNotNull { operated(it, packs, work.iconOf) } },
        combine(work.updates, work.packs) { all, packs -> all.mapNotNull { (id, status) -> updated(id, status, packs, work.iconOf) } },
        work.content.map { all -> all.map { (folder, run) -> contentUpdated(folder, run) } },
        combine(work.launches, work.launch, work.packs) { all, launch, packs -> all.mapNotNull { (id, at) -> launched(id, at, launch, packs, work.iconOf) } },
    )
    return combine(parts) { lists -> lists.flatMap { it } }.stateIn(scope, SharingStarted.Eagerly, emptyList())
}

private fun installed(install: InstallSnapshot): ActivityReport {
    val phase = when (val at = install.phase) {
        is InstallPhase.Running -> ActivityPhase.Running(at.current.toLong(), at.total.toLong(), at.filename)
        is InstallPhase.Succeeded -> ActivityPhase.Succeeded
        is InstallPhase.Failed -> ActivityPhase.Failed(at.message)
        InstallPhase.Cancelled -> ActivityPhase.Cancelled
    }
    return ActivityReport(
        key = "install:${install.key}",
        kind = ActivityKind.Install,
        title = install.title,
        phase = phase,
        iconUrl = install.iconUrl,
        actions = cancelledBy(phase, PackKeys.CANCEL_INSTALL_ID, install.key),
    )
}

/** Null for one that was refused and touched nothing: whoever asked is told why where they asked. */
private fun operated(operation: PackOperation, packs: List<PackInstance>, iconOf: (PackInstance) -> String?): ActivityReport? {
    val phase = when (val at = operation.phase) {
        is PackOperationPhase.Running -> ActivityPhase.Running(at.current.toLong(), at.total.toLong(), at.path)
        is PackOperationPhase.Updated -> ActivityPhase.Succeeded
        is PackOperationPhase.Repaired -> if (at.failed.isEmpty()) ActivityPhase.Succeeded else ActivityPhase.Failed(at.failed.joinToString())
        is PackOperationPhase.Failed -> ActivityPhase.Failed(at.message)
        is PackOperationPhase.Refused, PackOperationPhase.PreviewStale, is PackOperationPhase.SourceRefused -> return null
    }
    val kind = if (operation.kind == PackOperationKind.Repair) ActivityKind.Repair else ActivityKind.Update
    return packs.report("operation", operation.instanceId, kind, phase, iconOf)
}

/**
 * Null for a check, under way or settled: it usually answers from a cache, and a surface that flashed for every one
 * would be noise. A check that settles takes an earlier failure with it, which is why these do not last.
 */
private fun updated(id: String, status: PackUpdateStatus, packs: List<PackInstance>, iconOf: (PackInstance) -> String?): ActivityReport? {
    val phase = when (status) {
        is PackUpdateStatus.Updated -> ActivityPhase.Succeeded
        is PackUpdateStatus.Failed -> ActivityPhase.Failed(status.reason)
        PackUpdateStatus.Checking, PackUpdateStatus.UpToDate, is PackUpdateStatus.Pending -> return null
    }
    return packs.report("update", id, ActivityKind.Update, phase, iconOf).copy(lasting = false)
}

/** A batch that lost a file did not succeed, however many landed. */
private fun contentUpdated(folder: String, run: InstanceContentUpdater.Run): ActivityReport = ActivityReport(
    key = "content:$folder",
    kind = ActivityKind.Update,
    title = run.title,
    phase = when {
        !run.finished -> ActivityPhase.Running(run.done.toLong(), run.total.toLong(), run.current)
        run.failed.isEmpty() -> ActivityPhase.Succeeded
        else -> ActivityPhase.Failed(run.failed.joinToString())
    },
)

/** Null once the game is up: the launch is over then, and a running game has places of its own. */
private fun launched(
    id: String,
    at: PackLaunch,
    launch: LaunchView,
    packs: List<PackInstance>,
    iconOf: (PackInstance) -> String?,
): ActivityReport? {
    val phase = when (at) {
        PackLaunch.Preparing -> ActivityPhase.Running(0, 0)
        is PackLaunch.Downloading -> (launch as? LaunchView.Downloading)
            ?.let { ActivityPhase.Running(it.file.toLong(), it.files.toLong()) } ?: ActivityPhase.Running(0, 0)
        PackLaunch.Failed -> ActivityPhase.Failed()
        PackLaunch.Running, PackLaunch.Stopping -> return null
    }
    return packs.report("launch", id, ActivityKind.Launch, phase, iconOf).copy(actions = cancelledBy(phase, PackKeys.STOP_PACK_ID, id))
}

private fun List<PackInstance>.report(
    what: String,
    id: String,
    kind: ActivityKind,
    phase: ActivityPhase,
    iconOf: (PackInstance) -> String?,
): ActivityReport {
    val pack = firstOrNull { it.id == id }
    return ActivityReport(key = "$what:$id", kind = kind, title = pack?.displayName ?: id, phase = phase, iconUrl = pack?.let(iconOf))
}

/** Work in progress offers its cancel, and work that ended has nothing left to stop. */
private fun cancelledBy(phase: ActivityPhase, command: String, argument: String): Map<ActivityAction, ActivityCall> =
    if (phase is ActivityPhase.Running) mapOf(ActivityAction.Cancel to ActivityCall(command, argument)) else emptyMap()
