package dev.hivens.player.api

import java.nio.file.Path

/** What [PlayerKeys.Do] is fired with. */
sealed interface PlayerCommand {
    data object Play : PlayerCommand
    data object Pause : PlayerCommand

    /** Pauses what plays and plays what does not: a media key. */
    data object Toggle : PlayerCommand

    /** Stops and goes back to the start. What is loaded stays loaded. */
    data object Stop : PlayerCommand

    data object Next : PlayerCommand
    data object Previous : PlayerCommand

    /** Goes to [positionMs]. With [track], the id of the track it was meant for, it does nothing once another is loaded. */
    data class SeekTo(val positionMs: Long, val track: String? = null) : PlayerCommand

    data class SeekBy(val offsetMs: Long) : PlayerCommand

    /** 0 to 1. */
    data class SetVolume(val volume: Float) : PlayerCommand

    data class SetRepeat(val mode: RepeatMode) : PlayerCommand

    /** Plays the entry [index] of the queue. */
    data class PlayAt(val index: Int) : PlayerCommand

    data class RemoveAt(val index: Int) : PlayerCommand

    /**
     * Replaces the queue with [files]. It goes to the player that opens files, whoever holds the channel, and that player
     * takes the channel. It plays on if it was playing, and is only loaded otherwise.
     */
    data class Open(val files: List<Path>) : PlayerCommand

    /** Adds [files] to the end of the queue of the player that opens files. */
    data class Enqueue(val files: List<Path>) : PlayerCommand
}
