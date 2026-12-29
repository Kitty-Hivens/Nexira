package dev.hivens.music

import dev.hivens.player.api.RepeatMode
import dev.hivens.player.api.Track

/**
 * The entry a finished track hands over to, or null when the queue is done.
 *
 * [RepeatMode.One] answers the entry itself, so a skip under that mode starts it over.
 */
internal fun nextQueueIndex(size: Int, index: Int, repeat: RepeatMode): Int? = when {
    size <= 0 || index < 0 -> null
    repeat == RepeatMode.One -> index
    index + 1 < size -> index + 1
    // Round the queue, which for a queue of one is the same entry again: that is
    // what the mode said, and it is what looping a single track used to do.
    repeat == RepeatMode.Queue -> 0
    else -> null
}

/**
 * The entry a skip-back lands on. Stops at the front under every mode but
 * [RepeatMode.Queue], which wraps to the end: a queue the user can walk forward
 * round the loop but not backward round it is a loop in one direction only.
 */
internal fun previousQueueIndex(size: Int, index: Int, repeat: RepeatMode): Int? = when {
    size <= 0 || index < 0 -> null
    repeat == RepeatMode.One -> index
    index - 1 >= 0 -> index - 1
    repeat == RepeatMode.Queue -> size - 1
    else -> null
}

/** What a queue looks like after one entry is dropped out of it. */
internal data class QueueEdit(
    val queue: List<Track>,
    val index: Int,
    /** True when the dropped entry was the one loaded, so the engine has to move. */
    val reload: Boolean,
)

/**
 * Drops [removeAt] from [queue], and says where the loaded entry went.
 *
 * Three cases and only one of them is obvious. Removing something BEFORE the
 * loaded entry shifts it down by one without touching the engine, which is the
 * case that silently plays the wrong row if the index is not moved. Removing the
 * loaded entry itself hands the engine to whatever slid into that slot, or to the
 * new last entry when it was the tail. Removing something after it changes
 * nothing. Null means the request named an entry that is not there.
 */
internal fun removeFromQueue(queue: List<Track>, index: Int, removeAt: Int): QueueEdit? {
    if (removeAt !in queue.indices) return null
    val shortened = queue.toMutableList().also { it.removeAt(removeAt) }
    return when {
        shortened.isEmpty() -> QueueEdit(shortened, -1, reload = false)
        removeAt < index -> QueueEdit(shortened, index - 1, reload = false)
        removeAt > index -> QueueEdit(shortened, index, reload = false)
        else -> QueueEdit(shortened, index.coerceAtMost(shortened.lastIndex), reload = true)
    }
}
