package dev.hivens.packs.update

import dev.hivens.packs.api.PackUpdateView
import kotlinx.coroutines.flow.StateFlow

/**
 * Per-instance pack-update state, shared between the background auto-updater
 * (its passes write here) and manual check/apply flows ([report]), so ambient
 * consumers -- card badges, the hero chip, the notification driver -- reflect
 * one coherent reality regardless of who moved the instance.
 */
interface PackUpdateStatusHub {
    val statuses: StateFlow<Map<String, PackUpdateView>>

    /** Publish the outcome of a manual check/apply for [id] (e.g. clear a stale Pending). */
    fun report(id: String, status: PackUpdateView)

    /** Takes back what was said of [id], where the pack was moved by hand and nobody has asked its source since. */
    fun forget(id: String)
}
