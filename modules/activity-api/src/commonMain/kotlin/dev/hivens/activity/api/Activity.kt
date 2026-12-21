package dev.hivens.activity.api

/** The kind of an activity: work with an end. A running game is not an activity, it has its own controls. */
enum class ActivityKind { Install, Update, Sync, Repair, Launch }

/** An action an activity offers. A surface maps it to its own label. */
enum class ActivityAction {
    Cancel,
    Pause,

    /**
     * Removes the entry. Acts on the record, not the work, so the surface adds it and no source offers it. A failed entry
     * stays until dismissed.
     */
    Dismiss,
}

sealed interface ActivityPhase {
    /**
     * In progress. [total] of zero or less means the size is unknown, shown as indeterminate. [detail] is machine text,
     * such as a file name, redacted on the way into the registry.
     */
    data class Running(val done: Long, val total: Long, val detail: String? = null) : ActivityPhase

    data object Succeeded : ActivityPhase

    /** [reason] is an exception message, redacted on the way in, or null where the source has none. */
    data class Failed(val reason: String? = null) : ActivityPhase

    data object Cancelled : ActivityPhase
}

val ActivityPhase.isTerminal: Boolean get() = this !is ActivityPhase.Running

/**
 * One activity, running or just finished. Plain data: actions go through [ActivityKeys.Perform]. [key] identifies it
 * across reports, so progress replaces the entry instead of adding one.
 */
data class Activity(
    val key: String,
    val kind: ActivityKind,
    val title: String,
    val iconUrl: String? = null,
    val phase: ActivityPhase,
    val startedAtMillis: Long,
    val updatedAtMillis: Long,
    val actions: Set<ActivityAction> = emptySet(),
)
