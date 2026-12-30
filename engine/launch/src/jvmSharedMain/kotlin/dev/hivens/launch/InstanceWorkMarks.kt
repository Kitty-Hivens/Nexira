package dev.hivens.launch

import dev.hivens.packs.api.InstanceWorkRegistry.Claim
import dev.hivens.packs.api.InstanceWorkRegistry
import dev.hivens.packs.api.InstanceWork
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicBoolean

/**
 * [InstanceWorkRegistry] in memory. Two pieces of work on one pack can overlap, so each is counted rather than a single
 * slot being set and cleared, and [current] has the one started most recently.
 */
class InstanceWorkMarks : InstanceWorkRegistry {
    private val active = MutableStateFlow<Map<String, List<InstanceWork>>>(emptyMap())
    private val _current = MutableStateFlow<Map<String, InstanceWork>>(emptyMap())

    override val current: StateFlow<Map<String, InstanceWork>> = _current.asStateFlow()

    override suspend fun <T> during(instanceId: String, work: InstanceWork, block: suspend () -> T): T {
        change(instanceId) { it + work }
        try {
            return block()
        } finally {
            unmark(instanceId, work)
        }
    }

    override fun claim(instanceId: String, work: InstanceWork, alongside: Set<InstanceWork>): Claim =
        synchronized(this) {
            active.value[instanceId].orEmpty().lastOrNull { it !in alongside }?.let { return Claim.Taken(it) }
            change(instanceId) { it + work }
            val released = AtomicBoolean(false)
            Claim.Held { if (released.compareAndSet(false, true)) unmark(instanceId, work) }
        }

    private fun unmark(instanceId: String, work: InstanceWork) =
        change(instanceId) { list -> list.toMutableList().also { it.removeAt(it.lastIndexOf(work)) } }

    private fun change(instanceId: String, edit: (List<InstanceWork>) -> List<InstanceWork>) {
        synchronized(this) {
            active.update { all ->
                val next = edit(all[instanceId].orEmpty())
                if (next.isEmpty()) all - instanceId else all + (instanceId to next)
            }
            _current.value = active.value.mapValues { it.value.last() }
        }
    }
}
