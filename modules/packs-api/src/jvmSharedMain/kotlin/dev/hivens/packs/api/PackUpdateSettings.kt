package dev.hivens.packs.api

import kotlinx.serialization.Serializable

/**
 * What the update pass does with a build on another version of Minecraft or on another loader, or one that cannot be
 * compared with what is installed. A newer version of the same loader is applied whatever this says, see [CompatChange.isSafe].
 */
@Serializable
enum class RuntimeChangePolicy {
    /** Says the build is there and waits for the person to apply it. */
    Ask,

    /** Applies it as any other. A snapshot is taken first, as before every update. */
    SnapshotThenApply,

    /** Leaves the pack on its build. The newer one is still shown, and nothing asks about it. */
    Hold,
}

/**
 * What the person chose about packs updating by themselves, the packs module's settings domain: read through
 * [PackKeys.Settings] and changed through [PackKeys.UpdateSettings]. A pack leaves the pass with
 * [PackInstance.followLatest] off, whatever is chosen here.
 */
@Serializable
data class PackUpdateSettings(
    /** Whether the installed packs are moved to their latest builds once a start. */
    val auto: Boolean = true,

    /** Asked only while [auto] is on. */
    val runtimeChange: RuntimeChangePolicy = RuntimeChangePolicy.Ask,
)
