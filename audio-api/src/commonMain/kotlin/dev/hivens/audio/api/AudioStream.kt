package dev.hivens.audio.api

/**
 * What a stream is for, which the desktop reads as policy rather than as a label.
 *
 * A sound server routes by it, decides what a media key pauses, and decides what ducks under what:
 * a notification over music is the case every desktop handles, and it can only handle it where the
 * two streams say which they are. Getting it wrong is not cosmetic. A video announcing itself as
 * music is paused by a key meant for the music player and ducked by nothing.
 */
public enum class AudioRole {
    /** A track the person chose to play. */
    Music,

    /** The soundtrack of a picture, which is paused and resumed with the picture. */
    Video,

    /** A sound the interface makes in answer to something: a press, a landing, a step. */
    Interface,

    /** A sound that announces something, which a desktop may let through while other sound is ducked. */
    Notification,
}

/**
 * What a caller asks the output for.
 *
 * One value rather than a list of parameters, because this is what an API carries: data, which can
 * gain a field without every implementation and every call site changing shape. A functional
 * interface may have one abstract method, so growing this by overloads would have cost one per
 * combination.
 */
public data class AudioStream(
    /** What it is for, which the desktop reads as policy. */
    val role: AudioRole,

    /** How deep it may buffer. */
    val latency: AudioLatency = AudioLatency.Balanced,

    /**
     * What the stream says it is playing, shown under the launcher's own name in a mixer.
     *
     * A track's title where there is one, a phrase in the launcher's words where the sound has no
     * title of its own, and null to say nothing. A person reads it in their own desktop's volume
     * panel, so a caller that passes one passes it translated.
     */
    val name: String? = null,
)
