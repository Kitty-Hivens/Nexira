package dev.hivens.packs.api

import kotlinx.coroutines.flow.StateFlow

/**
 * Whose files a live game is using, for whatever rewrites a pack or warns before it. A service the launch answers, and
 * nothing of the launch itself.
 */
interface RunningPackSource {

    /** The pack whose game runs, by the id of its record, or null while none does. */
    val runningPackInstanceId: StateFlow<String?>
}
