package dev.hivens.packs.launches

import dev.hivens.accounts.TwoFactorLaunchGate
import dev.hivens.auth.SessionData
import dev.hivens.launch.LaunchError
import dev.hivens.launch.LaunchLogEvent
import dev.hivens.launch.LaunchState
import dev.hivens.packs.api.PackAuthRequirement
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackLaunch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(PackLaunches::class.java)

/**
 * Where the launch of each pack stands, and what is said of it through [notices]. The launch reports its state and names
 * no pack, so [follow] binds what it reports from then on to the pack it was started for.
 */
internal class PackLaunches(
    private val states: StateFlow<LaunchState>,
    private val events: Flow<LaunchLogEvent>,
    private val notices: LaunchNotices,
    /** Who asks the person for a second factor, null where the build carries no accounts. */
    private val secondFactor: TwoFactorLaunchGate?,
    private val scope: CoroutineScope,
    /** Starts a pack again with a session a code was given for, and answers whether the launch was taken. */
    private val relaunch: (SessionData, PackInstance) -> Boolean,
) {
    private val launches = MutableStateFlow<Map<String, PackLaunch>>(emptyMap())

    /** By pack id. A failed launch stays until its pack is launched again. */
    val all: StateFlow<Map<String, PackLaunch>> = launches.asStateFlow()

    private class Following(val packId: String, val job: Job)

    private var following: Following? = null

    /**
     * Follows the launch just taken for [pack]. Call it only for a launch that was taken: one is taken only after the
     * last has ended, so whatever was followed before is over even where its end was never seen, the state being
     * conflated, and is let go of here.
     */
    fun follow(pack: PackInstance) {
        val job = scope.launch(start = CoroutineStart.LAZY) { watch(pack) }
        val before = synchronized(this) { following.also { following = Following(pack.id, job) } }
        before?.job?.cancel()
        if (before != null && before.packId != pack.id) set(before.packId, null)
        job.start()
    }

    private suspend fun watch(pack: PackInstance) {
        // What the launch warns of comes beside its state, and that flow never ends by itself.
        val warnings = scope.launch { events.collect { notices.warned(pack, it) } }
        var ran = false
        try {
            states
                .transformWhile { state ->
                    emit(state)
                    state !is LaunchState.Idle && state !is LaunchState.Error
                }
                .collect { state ->
                    if (state is LaunchState.GameRunning) ran = true
                    reached(pack, state, ran)
                }
        } finally {
            warnings.cancel()
        }
    }

    /** [ran] is whether the game has come up. A launch cancelled before that ended no session. */
    private fun reached(pack: PackInstance, state: LaunchState, ran: Boolean) {
        when (state) {
            is LaunchState.Prepare -> set(pack.id, PackLaunch.Preparing)
            is LaunchState.Downloading -> set(pack.id, PackLaunch.Downloading(state.fraction()))
            is LaunchState.GameRunning -> {
                set(pack.id, PackLaunch.Running)
                notices.running(pack)
            }
            is LaunchState.Stopping -> set(pack.id, PackLaunch.Stopping)
            is LaunchState.Error -> failed(pack, state.reason)
            LaunchState.Idle -> {
                set(pack.id, null)
                if (ran) notices.ended(pack)
            }
        }
    }

    /** Null while the size is not known, which reads as going on for as long as it takes. */
    private fun LaunchState.Downloading.fraction(): Float? = when {
        totalBytes > 0L -> downloadedBytes.toFloat() / totalBytes
        downloadedBytes > 0L -> null
        else -> 0f
    }

    private fun failed(pack: PackInstance, reason: LaunchError) {
        if (reason == LaunchError.TwoFactorExpired && secondFactor != null) {
            // A step the launch waits on. The person gives a code once and the same pack starts again.
            set(pack.id, null)
            val serverId = pack.cachedManifest?.authRequirement?.scServerId.orEmpty()
            secondFactor.request(pack.displayName, PackAuthRequirement.SmartyCraft.PROVIDER_KEY, serverId) { session ->
                scope.launch { if (relaunch(session, pack)) follow(pack) else log.info("Pack {} was not started again after the code", pack.id) }
            }
            return
        }
        set(pack.id, PackLaunch.Failed)
        notices.failed(pack, reason)
    }

    private fun set(packId: String, launch: PackLaunch?) = launches.update { if (launch == null) it - packId else it + (packId to launch) }
}
