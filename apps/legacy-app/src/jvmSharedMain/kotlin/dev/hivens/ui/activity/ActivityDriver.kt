package dev.hivens.ui.activity

import dev.hivens.core.activity.ActivityAction
import dev.hivens.core.activity.ActivityKind
import dev.hivens.core.activity.ActivityPhase
import dev.hivens.core.activity.ActivityRegistry
import dev.hivens.core.api.interfaces.IPackRepository
import dev.hivens.core.update.PackUpdateStatus
import dev.hivens.core.update.PackUpdateStatusHub
import dev.hivens.launcher.InstallPhase
import dev.hivens.launcher.InstallSnapshot
import dev.hivens.launcher.instance.InstanceContentUpdater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory
import java.util.concurrent.ConcurrentHashMap

/**
 * Bridges the services that already publish their own progress into the single
 * [ActivityRegistry], the way [dev.hivens.ui.notifications.drivers.InstallDriver]
 * bridges them into the notification centre. Launch and game states are not here
 * because [dev.hivens.launch.LaunchState] carries no target identity -- the
 * launch driver is the only place that knows which pack a launch belongs to, so
 * it reports those itself.
 *
 * Nothing is localised on this path. The registry's title is a subject name (a
 * pack, a server), and the sentence around it is composed at render time from
 * [ActivityKind] and the phase, so a locale change needs no re-report.
 */
class ActivityDriver(
    private val registry: ActivityRegistry,
    // Flows rather than the services that own them. The driver reads exactly one
    // property from each, and depending on the whole service made it impossible
    // to exercise without standing up the installer graph and the sync service --
    // which is why the first test for this file tested the registry instead.
    private val installs: StateFlow<Map<String, InstallSnapshot>>,
    private val updates: StateFlow<Map<String, PackUpdateStatus>>,
    /** Per-file updates inside an instance's own folders, keyed by instance dir. */
    private val contentUpdates: StateFlow<Map<String, InstanceContentUpdater.Run>>,
    private val repository: IPackRepository,
    private val appScope: CoroutineScope,
) {
    /**
     * The phase last handed to the registry per key, so an unchanged one is not
     * handed over again.
     *
     * Every source here keeps its settled entries: the install service holds a
     * terminal snapshot until something dismisses it, the update hub never drops
     * a key, and the sync snapshot keeps its last per-server state. Each of them
     * re-emits the WHOLE map on any change to any member, so without this gate a
     * failure the user dismissed came straight back on the next tick of an
     * unrelated job -- and a settled entry had its eviction timer restarted ten
     * times a second, which meant it never left at all.
     *
     * A key its source has let go of is forgotten here too, as the install
     * notification driver forgets its own. Kept, an import dismissed after it
     * failed and retried into the same failure matched the remembered phase and
     * said nothing on the second try. Concurrent, because the three sources are
     * collected on the app scope, whose threads are many.
     */
    private val reported = ConcurrentHashMap<String, ActivityPhase>()

    private val log = LoggerFactory.getLogger(ActivityDriver::class.java)

    fun start() {
        appScope.launch {
            watched("installs") {
                installs.collect { snapshots ->
                    forgetGone(INSTALL, snapshots.values.mapTo(HashSet()) { it.key })
                    snapshots.values.forEach(::onInstall)
                }
            }
        }
        appScope.launch { watched("updates") { updates.collect(::onUpdates) } }
        appScope.launch {
            watched("content") {
                contentUpdates.collect { runs ->
                    forgetGone(CONTENT, runs.keys)
                    runs.forEach { (key, run) -> onContentUpdate(key, run) }
                }
            }
        }
    }

    /**
     * Runs one of the three collectors and says so if it ever stops.
     *
     * A collector that throws is not restarted here, because what would restart is
     * a feed whose source has just been found to produce something this cannot
     * handle. What it must not do is stop in silence: the surface then holds
     * whatever it was last told for the rest of the session, which from the outside
     * is a job that never finishes, and nothing anywhere names the cause. A report
     * of exactly that shape (a failed install still narrating progress, see the
     * issue this comment belongs to) could not be traced because this line did not
     * exist. Cancellation is the scope ending and is not a fault.
     */
    private suspend fun watched(what: String, body: suspend () -> Unit) {
        try {
            body()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            log.error("the {} feed stopped, so the activity surface will not change again this session", what, e)
        }
    }

    /**
     * Drops the remembered phase of every [prefix] key whose source no longer lists it.
     *
     * One last seen running goes off the surface as well. The sources hand over their latest map and not every one, so
     * an end that was dismissed at once is never seen here, and the entry stayed with a Cancel for work that was over.
     */
    private fun forgetGone(prefix: String, live: Set<String>) {
        reported.keys.filter { it.startsWith(prefix) && it.removePrefix(prefix) !in live }.forEach { key ->
            if (reported.remove(key) is ActivityPhase.Running) registry.dismiss(key)
        }
    }

    /** Report only what changed. Returns false when the registry already has this. */
    private fun changed(key: String, phase: ActivityPhase): Boolean {
        if (reported[key] == phase) return false
        reported[key] = phase
        return true
    }

    /** Forget a key so the next genuine report is treated as new. */
    private fun forget(key: String) {
        reported.remove(key)
        registry.dismiss(key)
    }

    private fun onInstall(snapshot: InstallSnapshot) {
        val phase = when (val p = snapshot.phase) {
            is InstallPhase.Running   -> ActivityPhase.Running(p.current.toLong(), p.total.toLong(), p.filename)
            is InstallPhase.Succeeded -> ActivityPhase.Succeeded
            is InstallPhase.Failed    -> ActivityPhase.Failed(p.message)
            InstallPhase.Cancelled    -> ActivityPhase.Cancelled
        }
        val key = "$INSTALL${snapshot.key}"
        if (!changed(key, phase)) return
        registry.report(
            key     = key,
            kind    = ActivityKind.Install,
            title   = snapshot.title,
            iconUrl = snapshot.iconUrl,
            phase   = phase,
            // Cancel is real here: the install service owns the job and deletes
            // the partial directory. Actions the launcher cannot actually
            // perform stay off the list -- a control that looks live and does
            // nothing is worse than no control.
            actions = if (phase is ActivityPhase.Running) setOf(ActivityAction.Cancel) else emptySet(),
        )
    }

    private suspend fun onUpdates(statuses: Map<String, PackUpdateStatus>) {
        for ((instanceId, status) in statuses) {
            val phase = when (status) {
                is PackUpdateStatus.Updated -> ActivityPhase.Succeeded
                is PackUpdateStatus.Failed  -> ActivityPhase.Failed(status.reason)
                // Not work in flight, so nothing to narrate -- and skipping the
                // report is not enough: the status map keeps its last value, so a
                // check that settles would leave whatever was reported before it
                // on screen for the rest of the session. Drop the entry instead.
                //
                // Checking is deliberately in this group. An update check is a
                // sub-second call that usually answers from cache, and a surface
                // that flashes for every one of them is noise, not information.
                PackUpdateStatus.Checking,
                PackUpdateStatus.UpToDate,
                is PackUpdateStatus.Pending -> {
                    forget("update:$instanceId")
                    continue
                }
            }
            val key = "update:$instanceId"
            if (!changed(key, phase)) continue
            val name = repository.get(instanceId)?.displayName ?: instanceId
            registry.report(
                key   = key,
                kind  = ActivityKind.Update,
                title = name,
                phase = phase,
            )
        }
    }

    /**
     * A batch of per-file updates inside one instance.
     *
     * Reported here rather than drawn by the tab that started it: the batch
     * outlives that tab, and a band across the content list is chrome in the
     * middle of the thing being changed. The pill is where the launcher already
     * says what it is doing, and it survives navigating away.
     *
     * The count IS the measure -- files done out of files planned -- so a run
     * needs no separate progress model. A batch that lost some files reports
     * Failed even though most of them landed, because "forty of fifty two" is
     * not a success anyone should have to read twice.
     */
    private fun onContentUpdate(key: String, run: InstanceContentUpdater.Run) {
        val phase = when {
            !run.finished        -> ActivityPhase.Running(run.done.toLong(), run.total.toLong(), run.current)
            run.failed.isEmpty() -> ActivityPhase.Succeeded
            else                 -> ActivityPhase.Failed(run.failed.joinToString(", "))
        }
        val activityKey = "$CONTENT$key"
        if (!changed(activityKey, phase)) return
        registry.report(
            key   = activityKey,
            kind  = ActivityKind.Update,
            title = run.title,
            phase = phase,
        )
    }

    private companion object {
        const val INSTALL = "install:"
        const val CONTENT = "content:"
    }
}
