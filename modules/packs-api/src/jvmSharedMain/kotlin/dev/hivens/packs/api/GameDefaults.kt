package dev.hivens.packs.api

import kotlinx.serialization.Serializable

/**
 * What a game is started with where its pack has no value of its own. One set for the whole launcher, kept in its
 * settings. There is no Java here: which one a pack runs on is declared by its loader.
 */
@Serializable
data class GameDefaults(
    /** Heap in MB, or [InstanceRuntime.NO_PINNED_MEMORY] to size each pack from the machine and from its own sessions. */
    val memoryMb: Int = InstanceRuntime.NO_PINNED_MEMORY,
    val jvmArgs: String? = null,
    val fullScreen: Boolean = false,
    /** The size the game's window opens at. Null for either leaves the size to the client, which remembers its last. */
    val windowWidth: Int? = null,
    val windowHeight: Int? = null,
) {
    val hasWindowSize: Boolean get() = windowWidth != null && windowHeight != null
    val setsMemory: Boolean get() = memoryMb > 0
    val setsWindow: Boolean get() = fullScreen || hasWindowSize
}

/** This runtime as a launch reads it: what the pack does not set itself is taken from [defaults]. */
fun InstanceRuntime.filledFrom(defaults: GameDefaults): InstanceRuntime {
    val memory = if (setsMemory) this else copy(memoryMb = defaults.memoryMb, fixedMemory = defaults.setsMemory)
    val window = if (setsWindow) memory else memory.copy(
        fullScreen = defaults.fullScreen,
        windowSizeOverride = defaults.hasWindowSize,
        windowWidth = defaults.windowWidth ?: windowWidth,
        windowHeight = defaults.windowHeight ?: windowHeight,
    )
    return window.copy(jvmArgs = jvmArgs ?: defaults.jvmArgs)
}
