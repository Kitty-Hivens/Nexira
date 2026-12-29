package dev.hivens.player

import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.TakenContribution
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory

/**
 * What [open] makes of each contribution among [taken], made once and kept while its module is there, in a scope of its own
 * that goes with it.
 */
internal class Contributed<C : ModuleContribution, T : Any>(
    taken: StateFlow<List<TakenContribution<ModuleContribution>>>,
    private val scope: CoroutineScope,
    private val only: (List<TakenContribution<ModuleContribution>>) -> List<TakenContribution<C>>,
    private val open: (TakenContribution<C>, CoroutineScope) -> T,
) {
    private class Open<T>(val made: T, val scope: CoroutineScope)

    /** By the contribution itself: a jar loaded again brings a new one. */
    private var opened: Map<C, Open<T>> = emptyMap()
    private val made = MutableStateFlow<List<T>>(emptyList())
    val all: StateFlow<List<T>> = made.asStateFlow()

    init {
        // At once for what is there, so the first reader finds it.
        follow(taken.value)
        val _ = scope.launch { taken.collect(::follow) }
    }

    @Synchronized
    private fun follow(taken: List<TakenContribution<ModuleContribution>>) {
        val wanted = only(taken)
        val gone = opened - wanted.map { it.item }.toSet()
        opened = wanted.mapNotNull { (opened[it.item] ?: opened(it))?.let { open -> it.item to open } }.toMap()
        made.value = opened.values.map { it.made }
        // After the list has let them go, so nobody is left with one that has closed.
        gone.values.forEach { it.scope.cancel() }
    }

    private fun opened(taken: TakenContribution<C>): Open<T>? {
        val own = CoroutineScope(scope.coroutineContext + SupervisorJob(scope.coroutineContext.job))
        return try {
            Open(open(taken, own), own)
        } catch (e: Exception) {
            log.warn("{} of {} did not open", taken.item.id, taken.moduleId, e)
            own.cancel()
            null
        }
    }

    private companion object {
        val log = LoggerFactory.getLogger(Contributed::class.java)
    }
}
