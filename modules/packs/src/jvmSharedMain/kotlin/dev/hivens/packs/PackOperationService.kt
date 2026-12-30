package dev.hivens.packs

import dev.hivens.packs.api.InstanceWork
import dev.hivens.packs.api.OperationStatus
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.InstanceWorkRegistry
import dev.hivens.packs.instance.InstanceSizeService
import dev.hivens.packs.sources.SourceCannotException
import dev.hivens.packs.api.PackOperationKind
import dev.hivens.packs.api.PackOperationView
import dev.hivens.packs.sources.SourceRefusedException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory
import java.util.concurrent.ConcurrentHashMap

/** What holds the pack while an operation of this kind runs. A reattach moves the pack to a build as an update does. */
private val PackOperationKind.work: InstanceWork
    get() = if (this == PackOperationKind.Repair) InstanceWork.Repair else InstanceWork.Update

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

    private val _operations = MutableStateFlow<Map<String, PackOperationView>>(emptyMap())
    val operations: StateFlow<Map<String, PackOperationView>> = _operations

    // Live jobs keyed the same way as [_operations]. A terminal phase outlives its
    // job (the map keeps it until dismissed); the job is removed in finally.
    private val jobs = ConcurrentHashMap<String, Job>()

    /**
     * Run [block] as [kind] on [instance], or refuse (returning false) when that
     * instance already has an operation in flight. [block] gets a progress sink
     * and returns the terminal phase; a throw becomes [OperationStatus.Failed], and a
     * refusal of the pack's source [OperationStatus.SourceRefused].
     */
    fun start(
        instance: PackInstance,
        kind: PackOperationKind,
        block: suspend (progress: (current: Int, total: Int, path: String) -> Unit) -> OperationStatus,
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
                publish(id, kind, OperationStatus.Refused(claim.by))
                return false
            }
        }

        publish(id, kind, OperationStatus.Running(0, 0, ""))
        val job = scope.launch {
            try {
                val outcome = block { current, total, path -> publish(id, kind, OperationStatus.Running(current, total, path)) }
                publish(id, kind, outcome)
            } catch (e: CancellationException) {
                // Only process shutdown cancels these. Drop the entry rather than
                // leaving a Running phase nothing will ever finish.
                _operations.update { it - id }
                throw e
            } catch (e: SourceRefusedException) {
                log.info("pack operation {} refused for {}: {}", kind, id, e.message)
                publish(id, kind, OperationStatus.SourceRefused(e.origin.id, (e as? SourceCannotException)?.operation))
            } catch (e: Exception) {
                log.warn("pack operation {} failed for {}", kind, id, e)
                publish(id, kind, OperationStatus.Failed(e.message ?: e::class.simpleName.orEmpty()))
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

    private fun publish(instanceId: String, kind: PackOperationKind, status: OperationStatus) {
        _operations.update { it + (instanceId to PackOperationView(kind, status)) }
    }
}
