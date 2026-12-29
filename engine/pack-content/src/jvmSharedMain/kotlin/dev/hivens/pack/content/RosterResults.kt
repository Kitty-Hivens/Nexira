package dev.hivens.pack.content

/**
 * A read-only reading of `mods/` against what the pack declared.
 *
 * [foreign] is what [RosterVerdict.removed] would have been, loadable archives the
 * pack does not name, except that nothing was removed. Separate from that verdict
 * on purpose: "I removed these" and "these are here" are different claims, and a
 * type that can express only the first would have to lie to express the second.
 */
data class RosterInspection(
    val foreign: List<String> = emptyList(),
    /** Named by the pack, present on disk, and not the bytes the pack named. */
    val mismatched: List<String> = emptyList(),
    /** Named by the pack, present on disk, and not readable: checked, not judged. */
    val unreadable: List<String> = emptyList(),
    /** False when there was no roster to check against, which is not the same as a clean one. */
    val checkable: Boolean = true,
) {
    val isClean: Boolean get() = foreign.isEmpty() && mismatched.isEmpty() && unreadable.isEmpty()

    /** Everything worth naming in a message, foreign content first. */
    val findings: List<String> get() = foreign + mismatched + unreadable
}

/**
 * Outcome of holding an instance to its pack.
 *
 * [verified] false means the instance was NOT brought in line with the pack, for
 * either of two reasons, and both deny the launch a session token.
 *
 * The first is that there was no roster to check against: an instance from before
 * the file existed, or one whose roster could not be read. Nothing is deleted in that
 * case (an empty roster is indistinguishable from "the pack has no mods", and acting
 * on the guess would empty a working instance).
 *
 * The second is [blocked]: files the roster does not name that could not be removed:
 * read-only, denied by permissions, or held open. That is not a technicality. Making
 * the file undeletable is precisely how one keeps something in `mods/` across a launch,
 * so a failed delete has to read as "this instance is not what the pack says it is",
 * never as "nothing to remove".
 *
 * [mismatched] and [unreadable] both also deny the token, and they are still kept
 * apart, because only one of them is a finding about the player. A file that would
 * not open says nothing about its contents, and the launcher has no business saying
 * otherwise in a log the player reads.
 */
data class RosterVerdict(
    val verified: Boolean,
    val removed: List<String> = emptyList(),
    val blocked: List<String> = emptyList(),
    /** Named by the pack, present on disk, and not the bytes the pack named. */
    val mismatched: List<String> = emptyList(),
    /** Named by the pack, present on disk, and not readable: checked, not judged. */
    val unreadable: List<String> = emptyList(),
)

/** What [ModRoster.dropStrays] removed from `mods/`, and what would not go. Paths relative to the instance. */
data class StrayDrop(val removed: List<String>, val blocked: List<String>)

/**
 * What a strict reading of `mods/` found: the [strays] a reattach removes, and the files it could not judge,
 * which it refuses over. Paths relative to the instance.
 */
data class StrayScan(val strays: List<String>, val unreadable: List<String>)
