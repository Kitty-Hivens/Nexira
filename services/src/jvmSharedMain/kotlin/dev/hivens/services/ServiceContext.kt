package dev.hivens.services

import dev.hivens.widget.model.ScopeLevel
import kotlinx.coroutines.CoroutineScope

/** What a level hands a module's service while making it. */
interface ServiceContext {
    /** The kind of level the service is made for. */
    val level: ScopeLevel

    /** Cancelled when that level's services close, so the work the service started stops with it. */
    val coroutineScope: CoroutineScope

    /**
     * The other services as every module sees them at that level: what modules declared
     * and the host types the host offers to every module alike.
     */
    val services: LevelServices
}
