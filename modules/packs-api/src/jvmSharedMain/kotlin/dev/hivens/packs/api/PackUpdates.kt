package dev.hivens.packs.api

/** Whether a pack can move to another build, and what the move would be. */
sealed interface UpdateCheck {
    /** The installed build is the one the source offers. */
    data object UpToDate : UpdateCheck

    /**
     * Another build is there: newer for an update, older where the source moved its latest back.
     *
     * [plan] is null where the source cannot say which files a build carries without the whole build being
     * fetched. Null is not computed, an empty plan is a move that changes no file.
     */
    data class Available(
        val fromVersion: String?,
        val toVersion: String,
        val direction: UpdateDirection,
        val compat: CompatChange,
        val plan: UpdatePlan?,
        /** What identifies the target build, see [PackBuild.key]. The label where the source has nothing else. */
        val targetKey: String = toVersion,
    ) : UpdateCheck
}

/**
 * Which way a move between builds goes, by the order of the source's own listing. A version number is not
 * compared: a source may number builds in a way that does not sort.
 */
enum class UpdateDirection {
    Newer,
    Older,

    /** No build installed to compare with, or one the listing does not carry. */
    Unknown,
}

/** What applying an update or a switch did. A failure is thrown. */
sealed interface UpdateOutcome {
    /** The pack is on [toVersion]. [plan] is null for the reason [UpdateCheck.Available.plan] can be. */
    data class Applied(
        val toVersion: String,
        val compat: CompatChange,
        val plan: UpdatePlan?,
    ) : UpdateOutcome

    /** The pack was on the build asked for already, and nothing was fetched or written. */
    data object AlreadyCurrent : UpdateOutcome
}

/**
 * What moving a pack to another build does to its files, as paths relative to the pack's folder. A file
 * the player added is in no list.
 */
data class UpdatePlan(
    /** In the target build and not on disk. */
    val toAdd: List<String> = emptyList(),
    /** On disk with other bytes than the target's, and not edited by the player. */
    val toUpdate: List<String> = emptyList(),
    /** Placed by the installed build, dropped by the target, and not edited by the player. */
    val toDelete: List<String> = emptyList(),
    /** Edited by the player and changed by the target: the player's copy stays, the build's lands as `<path>.new`. */
    val conflicts: List<String> = emptyList(),
    /** Paths the move leaves alone because they are protected. */
    val skippedProtected: List<String> = emptyList(),
) {
    /** Whether the move writes or removes no file. */
    val isEmpty: Boolean
        get() = toAdd.isEmpty() && toUpdate.isEmpty() && toDelete.isEmpty() && conflicts.isEmpty()

    /** How many files the move writes or removes. */
    val changeCount: Int get() = toAdd.size + toUpdate.size + toDelete.size + conflicts.size
}

/**
 * A copy of a pack taken before an update, which the pack can be rolled back to. [fromVersion] is the build
 * the pack was on when it was taken.
 */
data class PackSnapshot(
    val id: String,
    val createdAtEpoch: Long,
    val fromVersion: String?,
)
