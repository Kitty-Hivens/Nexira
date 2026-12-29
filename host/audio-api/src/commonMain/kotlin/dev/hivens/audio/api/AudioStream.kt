package dev.hivens.audio.api

/**
 * What a stream is for. The sound server routes, pauses on media keys and ducks by it, so a wrong role changes
 * behaviour: a video marked as music is paused by the music player's key.
 */
public enum class AudioRole {
    /** A track the user chose to play. */
    Music,

    /** The sound of a video, paused and resumed with it. */
    Video,

    /** An interface sound in response to an action. */
    Interface,

    /** A notification sound. The desktop may duck other sound under it. */
    Notification,
}

/**
 * A stream request.
 *
 * - [name]: what the stream plays, shown under the launcher's name in the desktop's volume mixer. Pass it translated.
 *   Null shows nothing.
 */
public data class AudioStream(
    val role: AudioRole,

    val latency: AudioLatency = AudioLatency.Balanced,

    val name: String? = null,
)
