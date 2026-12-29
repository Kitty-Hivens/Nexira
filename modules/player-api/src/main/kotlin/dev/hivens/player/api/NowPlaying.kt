package dev.hivens.player.api

import dev.hivens.playback.api.Picture
import dev.hivens.playback.api.Playhead
import java.nio.file.Path

/** What the channel plays, whole: the default is a channel nothing holds. */
data class NowPlaying(
    val status: PlayerStatus = PlayerStatus.Empty,
    /** What is loaded, with its tags and its picture once they are read. Null exactly while [status] is Empty. */
    val track: Track? = null,
    val playhead: Playhead = Playhead(),
    /** Null while unknown, and for a source without an end. */
    val durationMs: Long? = null,
    /** The player's own volume, 0 to 1. */
    val volume: Float = 1f,
    /** What is loaded and what follows it. Entries carry the title of their file, not their tags. */
    val queue: List<Track> = emptyList(),
    /** The entry of [queue] that is loaded, or -1. */
    val index: Int = -1,
    val repeat: RepeatMode = RepeatMode.Off,
    /** What the player can do now. A control for anything else is disabled. */
    val can: Set<PlayerAbility> = emptySet(),
)

enum class PlayerStatus {
    /** Nothing is loaded. */
    Empty,

    /** Loaded and not started, or stopped, or played to its end. */
    Ready,
    Playing,
    Paused,

    /** What is loaded cannot be played. */
    Failed,
}

/** What a player may or may not be able to do. Every player plays, stops and has a volume. */
enum class PlayerAbility {
    /** Absent for a live stream, which goes on without whoever pauses it. */
    Pause,
    Seek,
    Next,
    Previous,
    Repeat,
    EditQueue,
}

/** What happens at the end of the queue. */
enum class RepeatMode {
    Off,

    /** The loaded entry again. */
    One,

    /** The queue from its start. */
    Queue,
}

/** One thing to play. [id] is stable while it stays in the queue, and differs between two entries of one file. */
data class Track(
    val id: String,
    val title: String,
    val artist: String? = null,
    val album: String? = null,
    val picture: Picture? = null,
    /** The file it is played from, or null where it is not a file. */
    val file: Path? = null,
)
