package dev.hivens.launch.api

import kotlinx.serialization.Serializable

/**
 * What a game is launched with where its pack sets nothing of its own. One set for every pack.
 *
 * There is no Java here: which one a pack runs on is declared by its loader, and one path for all of them would start
 * a loader written against Java 8 on a newer one.
 */
@Serializable
data class LaunchDefaults(
    /** Heap in MB, or [AUTOMATIC_MEMORY] to size each pack from the machine and from its own sessions. */
    val memoryMb: Int = AUTOMATIC_MEMORY,
    val jvmArgs: String? = null,
    val fullScreen: Boolean = false,
    /** The size the game's window opens at. Null for either leaves the size to the game. */
    val windowWidth: Int? = null,
    val windowHeight: Int? = null,
    /**
     * Whether automatic memory follows the sessions of a pack. Off, every pack without memory of its own gets the same,
     * worked out from the machine alone.
     */
    val memoryFollowsSessions: Boolean = true,
    /** Whether games are started offline: as the account they need, which has to be one that was signed in to, and without its token. */
    val offline: Boolean = false,
) {
    val hasWindowSize: Boolean get() = windowWidth != null && windowHeight != null
    val setsMemory: Boolean get() = memoryMb > AUTOMATIC_MEMORY
    val setsWindow: Boolean get() = fullScreen || hasWindowSize

    companion object {
        const val AUTOMATIC_MEMORY: Int = 0
    }
}
