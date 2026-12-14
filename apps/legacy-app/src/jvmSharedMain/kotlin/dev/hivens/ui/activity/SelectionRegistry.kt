package dev.hivens.ui.activity

import dev.hivens.activity.api.Selection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The second half of what the activity surface narrates, and the shorter-lived
 * one. An activity belongs to the launcher and outlives any screen; a selection
 * belongs to the view that owns it and dies when the user leaves.
 *
 * Keeping them apart is what lets one object carry both: the surface applies its
 * own rule for which takes the body, and neither registry has to know the other
 * exists.
 */
class SelectionRegistry {
    private val _selection = MutableStateFlow<Selection?>(null)

    val selection: StateFlow<Selection?> = _selection.asStateFlow()

    /** Publish, or pass null to say nothing is selected. */
    fun set(value: Selection?) {
        _selection.value = value?.takeIf { it.items.isNotEmpty() }
    }

    /**
     * Drop the selection if it is still the one [owner] published. A view clears
     * on its way out, and without the guard a slow teardown would wipe whatever
     * the next view had already put up.
     */
    fun clearIf(owner: Selection?) {
        if (owner != null && _selection.value === owner) _selection.value = null
    }
}
