package dev.hivens.packs

import dev.hivens.packs.api.OperationStatus
import dev.hivens.packs.api.PackOperationKind
import dev.hivens.packs.api.PackOperationView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The last operation on each pack and how it ended, since commands give no answer of their own.
 *
 * An update, a repair and a reattach are the operation service's, which publishes them in [operations] while they run and
 * after they end. A delete, a detach and a check tell this directly. Whichever changed last for a pack is what shows.
 */
class PackOutcomes(operations: StateFlow<Map<String, PackOperationView>>, scope: CoroutineScope) {

    private val lock = Any()

    private val _all = MutableStateFlow(operations.value)

    /** The last operation per pack id. */
    val all: StateFlow<Map<String, PackOperationView>> = _all.asStateFlow()

    // What the service last published, to tell its own changes from what was written over them.
    private var seen: Map<String, PackOperationView> = operations.value

    init {
        scope.launch {
            operations.collect { now ->
                synchronized(lock) {
                    val changed = now.filter { (id, op) -> seen[id] != op }
                    // An entry the service dropped goes only where it is still what shows.
                    val dropped = (seen.keys - now.keys).filter { id -> _all.value[id] == seen.getValue(id) }
                    seen = now
                    _all.update { current -> current - dropped.toSet() + changed }
                }
            }
        }
    }

    /**
     * Shows an operation of [kind] as started and answers its entry for [ended], or null where another one is running on
     * the pack, which goes on being shown.
     */
    fun started(packId: String, kind: PackOperationKind): PackOperationView? = synchronized(lock) {
        if (_all.value[packId]?.isRunning == true) return null
        PackOperationView(kind, OperationStatus.Running(done = 0, total = 0)).also { put(packId, it) }
    }

    /** The operation shown as [started] ended as [status]. Says nothing where something else is shown by now. */
    fun ended(packId: String, started: PackOperationView?, status: OperationStatus) {
        synchronized(lock) { if (started != null && _all.value[packId] === started) put(packId, started.copy(status = status)) }
    }

    /** Forgets what ended on the pack [packId], and a check nobody waits for any more. Anything else that runs stays. */
    fun dismiss(packId: String) {
        synchronized(lock) {
            val shown = _all.value[packId] ?: return
            if (!shown.isRunning || shown.kind == PackOperationKind.Check) _all.update { it - packId }
        }
    }

    private fun put(packId: String, operation: PackOperationView) = _all.update { it + (packId to operation) }
}
