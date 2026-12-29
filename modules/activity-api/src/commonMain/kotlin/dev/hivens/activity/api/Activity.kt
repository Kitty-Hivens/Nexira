package dev.hivens.activity.api

/**
 * What kind of work an activity is, for a surface to say it in its own words. [Other] is for a module whose work is none
 * of the rest. A running game is not an activity: it has no end to wait for, and controls of its own.
 */
enum class ActivityKind { Install, Update, Repair, Launch, Other }

/** An action an activity offers. A surface maps it to its own label. */
enum class ActivityAction {
    /** Stops the work. Offered by the source of the activity, with what does it, see [ActivityReport.actions]. */
    Cancel,

    /**
     * Takes an activity that ended off the surface. Acts on the record and not on the work, so a surface offers it for
     * every one that ended and no source does. A failed one stays until it is dismissed.
     */
    Dismiss,
}

sealed interface ActivityPhase {
    /**
     * In progress. [total] of zero or less means the size is unknown, shown as indeterminate. [detail] is machine text,
     * such as a file name, redacted before a surface reads it.
     */
    data class Running(val done: Long, val total: Long, val detail: String? = null) : ActivityPhase

    data object Succeeded : ActivityPhase

    /** [reason] is an exception message, redacted before a surface reads it, or null where the source has none. */
    data class Failed(val reason: String? = null) : ActivityPhase

    data object Cancelled : ActivityPhase
}

val ActivityPhase.isTerminal: Boolean get() = this !is ActivityPhase.Running

/**
 * One activity as a surface reads it, running or just ended. Plain data: what is done to it goes through
 * [ActivityKeys.Perform]. [key] identifies it for as long as it is listed, so progress replaces the entry instead of
 * adding one.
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

/** An app command that takes a string, as data: its id and what it is run with. */
data class ActivityCall(val command: String, val argument: String)

/**
 * One activity as the module whose work it is tells it, in the list an [ActivitySource] names.
 *
 * A source lists what is, whole, each time anything changes. It may go on listing one that ended for as long as it
 * likes: an end already seen, or taken off by the person, is not news again.
 */
data class ActivityReport(
    /** Identifies the activity among those of its source. */
    val key: String,
    val kind: ActivityKind,
    /** What the work is about, a pack's name, as the person wrote it. Not a sentence, and not redacted. */
    val title: String,
    val phase: ActivityPhase,
    val iconUrl: String? = null,
    /** What can be done to the work, each with the command that does it. */
    val actions: Map<ActivityAction, ActivityCall> = emptyMap(),
    /**
     * Whether an end stays on the surface once the source no longer lists it. True for work whose failure nobody else
     * keeps. False where not listing it means it no longer holds, a check that found nothing wrong this time.
     */
    val lasting: Boolean = true,
)
