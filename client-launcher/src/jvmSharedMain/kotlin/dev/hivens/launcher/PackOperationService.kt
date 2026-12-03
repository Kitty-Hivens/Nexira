package dev.hivens.launcher

import dev.hivens.core.data.PackInstance
import dev.hivens.core.launch.InstanceWork
import dev.hivens.core.launch.InstanceWorkRegistry
import dev.hivens.launcher.instance.InstanceSizeService
import dev.hivens.launcher.sources.SourceCannotException
import dev.hivens.launcher.sources.SourceOperation
import dev.hivens.launcher.sources.SourceRefusedException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory
import java.util.concurrent.ConcurrentHashMap

/**
 * Which long operation an instance is running. They read differently: an update puts
 * a different build in place, a repair puts the installed one back, and a reattach
 * puts a detached pack back on its source's build. A reattach moves the instance to
 * a build like an update does, so it holds the instance as one, and it ends in
 * [PackOperationPhase.Updated] with the build it landed on.
 */
enum class PackOperationKind(internal val work: InstanceWork) {
    Update(InstanceWork.Update),
    Repair(InstanceWork.Repair),
    Reattach(InstanceWork.Update),
}

/** Lifecycle of one operation, published under the instance it runs on. */
sealed interface PackOperationPhase {
    data class Running(val current: Int, val total: Int, val path: String) : PackOperationPhase

    /** A finished update: the build now installed. */
    data class Updated(val version: String) : PackOperationPhase

    /**
     * A finished repair. Says what it looked at, not just that it ran.
     *
     * [failed] names what the run could not put right, and it is carried rather
     * than counted away: a repair that could not fetch half the pack used to reach
     * the surface as the same success line as one that found nothing wrong, and the
     * names are the only part a player can act on, since the answer to most of them
     * is to place the file by hand.
     */
    data class Repaired(
        val checked: Int,
        val repaired: Int,
        val failed: List<String> = emptyList(),
    ) : PackOperationPhase
    data class Failed(val message: String) : PackOperationPhase

    /**
     * Not started, because [work] holds the instance. Published rather than only
     * returned: the buttons that start an operation cannot see other work, and a
     * click that did nothing and said nothing read as a broken button.
     */
    data class Refused(val work: InstanceWork) : PackOperationPhase

    /**
     * Not done, because the pack no longer measured the way the preview the player
     * confirmed had said, and nothing was touched. Its own outcome rather than a
     * failure: nothing went wrong, and what to do next is compare again.
     */
    data object PreviewStale : PackOperationPhase

    /**
     * Not done, because the pack's source could not be asked, and nothing was touched:
     * no module that is loaded brings the source [origin] where [operation] is null, or
     * the source is loaded and cannot do [operation]. Its own outcome rather than a
     * failure, so a surface can say which, in the player's language.
     */
    data class SourceRefused(val origin: String, val operation: SourceOperation? = null) : PackOperationPhase
}

/** Observable state of the one operation an instance may have in flight or just finished. */
data class PackOperation(
    val instanceId: String,
    val kind: PackOperationKind,
    val phase: PackOperationPhase,
) {
    val isRunning: Boolean get() = phase is PackOperationPhase.Running
}

/**
 * App-scoped owner of the long operations that rewrite an installed instance --
 * an update apply, a repair. One at a time per instance, on the shared
 * process-lifetime [scope] rather than the composition that started it, with the
 * state published on [operations].
 *
 * Both properties are the point. A window is dismissed by Esc, by its scrim and
 * by its own close button, so a guard held in composable state is reset by every
 * one of those while the work is still running -- and the second run then races
 * the first for the same files, told the user nothing about the one already in
 * flight, and overwrote its progress. Publishing here instead means a re-entered
 * surface finds the operation it left running and narrates that one, and a second
 * start is refused where it is asked for rather than serialised deep in the
 * instance lock.
 *
 * A terminal phase outlives its job and stays until [dismiss], so a surface
 * reopened after the work finished still says how it ended.
 */
class PackOperationService(
    private val scope: CoroutineScope,
    private val sizes: InstanceSizeService,
    private val work: InstanceWorkRegistry,
) {
    private val log = LoggerFactory.getLogger(PackOperationService::class.java)

    private val _operations = MutableStateFlow<Map<String, PackOperation>>(emptyMap())
    val operations: StateFlow<Map<String, PackOperation>> = _operations

    // Live jobs keyed the same way as [_operations]. A terminal phase outlives its
    // job (the map keeps it until dismissed); the job is removed in finally.
    private val jobs = ConcurrentHashMap<String, Job>()

    /**
     * Run [block] as [kind] on [instance], or refuse (returning false) when that
     * instance already has an operation in flight. [block] gets a progress sink
     * and returns the terminal phase; a throw becomes [PackOperationPhase.Failed], and a
     * refusal of the pack's source [PackOperationPhase.SourceRefused].
     */
    fun start(
        instance: PackInstance,
        kind: PackOperationKind,
        block: suspend (progress: (current: Int, total: Int, path: String) -> Unit) -> PackOperationPhase,
    ): Boolean {
        val id = instance.id
        jobs[id]?.let { if (it.isActive) return false }
        // Other work on the instance, an install putting files in or content being
        // updated, is a refusal too: an update applied under it plans against files
        // that are about to change and leaves two builds of a mod behind. The mark is
        // taken here, before the job, so nothing can start in between.
        val mark = when (val claim = work.claim(id, kind.work)) {
            is InstanceWorkRegistry.Claim.Held -> claim.mark
            is InstanceWorkRegistry.Claim.Taken -> {
                publish(id, kind, PackOperationPhase.Refused(claim.by))
                return false
            }
        }

        publish(id, kind, PackOperationPhase.Running(0, 0, ""))
        val job = scope.launch {
            try {
                val outcome = block { current, total, path -> publish(id, kind, PackOperationPhase.Running(current, total, path)) }
                publish(id, kind, outcome)
            } catch (e: CancellationException) {
                // Only process shutdown cancels these. Drop the entry rather than
                // leaving a Running phase nothing will ever finish.
                _operations.update { it - id }
                throw e
            } catch (e: SourceRefusedException) {
                log.info("pack operation {} refused for {}: {}", kind, id, e.message)
                publish(id, kind, PackOperationPhase.SourceRefused(e.origin.id, (e as? SourceCannotException)?.operation))
            } catch (e: Exception) {
                log.warn("pack operation {} failed for {}", kind, id, e)
                publish(id, kind, PackOperationPhase.Failed(e.message ?: e::class.simpleName.orEmpty()))
            } finally {
                mark.release()
                jobs.remove(id)
                // Whatever the outcome, the files this walked over are not the ones
                // the last size measurement saw.
                sizes.measure(instance, force = true)
            }
        }
        // A job cancelled before its body ran never reaches the finally above.
        job.invokeOnCompletion { mark.release() }
        jobs[id] = job
        return true
    }

    /**
     * Evict a finished operation once its outcome has been read. A running one
     * stays: the surface that closes on top of it is not what ends it.
     */
    fun dismiss(instanceId: String) {
        _operations.update { current ->
            if (current[instanceId]?.isRunning != false) current else current - instanceId
        }
    }

    private fun publish(instanceId: String, kind: PackOperationKind, phase: PackOperationPhase) {
        _operations.update { it + (instanceId to PackOperation(instanceId, kind, phase)) }
    }
}
