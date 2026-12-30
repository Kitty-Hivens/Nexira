package dev.hivens.packs.api

import kotlinx.coroutines.flow.StateFlow

/**
 * Which packs have [InstanceWork] in progress, by the id of their record. Whatever rewrites a pack's files marks it here
 * first, so that no game starts over them and no other work begins beside it.
 */
interface InstanceWorkRegistry {
    /** The work in progress per pack. One absent from the map is free. */
    val current: StateFlow<Map<String, InstanceWork>>

    /** The work in progress on [instanceId], or null when there is none. */
    fun workOn(instanceId: String): InstanceWork? = current.value[instanceId]

    /** Runs [block] with [instanceId] marked as busy with [work]. The mark goes with the block however it ends. */
    suspend fun <T> during(instanceId: String, work: InstanceWork, block: suspend () -> T): T

    /**
     * Marks [instanceId] as busy with [work] unless other work holds it, as one
     * step. A look at [workOn] followed by [during] leaves a gap in which two pieces
     * of work both find the pack free and both start. [alongside] is the work
     * this one may share the pack with.
     */
    fun claim(instanceId: String, work: InstanceWork, alongside: Set<InstanceWork> = emptySet()): Claim

    /** What [claim] got: the mark, or the work that holds the pack. */
    sealed interface Claim {
        class Held(val mark: Mark) : Claim
        data class Taken(val by: InstanceWork) : Claim
    }

    /** A mark [claim] took. [release] clears it, and releasing it again does nothing. */
    fun interface Mark {
        fun release()
    }
}
