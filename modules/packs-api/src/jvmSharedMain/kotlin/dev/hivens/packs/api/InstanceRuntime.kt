package dev.hivens.packs.api

import kotlinx.serialization.Serializable

/**
 * What an instance says about the JVM it wants, which one, how much heap and which flags, what the game
 * window opens as and where the game goes. What the instance does not set is the launch's to fill in from
 * its own defaults.
 *
 * Every field defaults to what a fresh instance wants, so `InstanceRuntime()` is a valid starting state.
 * Optional content is not here: a record keeps that as a list of toggles on [PackInstance.optionalContent],
 * which covers mods, shaders and resource packs alike.
 */
@Serializable
data class InstanceRuntime(
    /**
     * Absolute path to a `java` / `java.exe` executable. Null means
     * "let JavaManagerService pick or download the version the pack
     * declares it needs". User-overridable for advanced setups (a
     * custom JDK with specific GC flags, a third-party Java with
     * patched modules, etc).
     */
    val javaPath: String? = null,
    /**
     * Heap the user pinned for this instance, in MB. Zero means they pinned nothing, which is
     * the state a record is created in and the state it stays in unless somebody picks a number:
     * the launch path sizes an unpinned instance from the machine and then from what the adaptive
     * sizer measured, and never reads this.
     */
    val memoryMb: Int = NO_PINNED_MEMORY,
    /**
     * Hold this instance to its [memoryMb] instead of sizing it from the machine. Default false, so a record
     * written before the field, and one nobody has touched, is sized rather than held to a stale number, and
     * the launcher's own setting governs it. Whoever lets a person pick a heap sets it true on the pick.
     */
    val fixedMemory: Boolean = false,
    /** The flags of this instance. Null takes the launch's default, and an empty text is none at all. */
    val jvmArgs: String? = null,
    val windowWidth: Int = WINDOW_WIDTH,
    val windowHeight: Int = WINDOW_HEIGHT,
    val fullScreen: Boolean = false,
    /**
     * Emit an explicit game-window size (`--width`/`--height`) at launch from
     * [windowWidth]/[windowHeight]. Default false so an instance keeps the
     * client's own remembered size; the pack window's resolution editor flips
     * it true on an explicit pick. A fresh opt-in field, as [fixedMemory] is, so a record written before it
     * stays on the client's own size rather than on a stale 925 by 530.
     */
    val windowSizeOverride: Boolean = false,
    /**
     * Whether the loader's own loading screen opens while mods load, for a loader that has one.
     * Null leaves it to the launcher, which turns it off on a Wayland session and
     * otherwise leaves the pack's own config as the pack shipped it. Null
     * rather than a flag so a record persisted before the field, and one nobody
     * has touched, takes the launcher's answer instead of a stored guess.
     */
    val earlyLoadingScreen: Boolean? = null,
    /**
     * Whether the heap here is this instance's own answer, also where the answer is to size it automatically.
     * Null in a record from before the field, where a pinned heap is an answer and anything else is not.
     */
    val ownMemory: Boolean? = null,
    /**
     * Whether [fullScreen] and the window size are this instance's own answer. Null in a record from before the
     * field. Such a record spells out `false` for both also where nobody touched them, so only a `true` counts.
     */
    val ownWindow: Boolean? = null,
    /**
     * The server this instance goes to whenever it is started with no other place named, by its address as the pack's list
     * has it, see [LaunchTarget.Server]. Null opens the game in its menu.
     */
    val server: String? = null,
) {
    val setsMemory: Boolean get() = ownMemory ?: fixedMemory
    val setsWindow: Boolean get() = ownWindow ?: (fullScreen || windowSizeOverride)

    companion object {
        /** [memoryMb] of a record nobody has pinned a heap on. */
        const val NO_PINNED_MEMORY = 0

        const val WINDOW_WIDTH = 925
        const val WINDOW_HEIGHT = 530
    }
}
