package dev.hivens.audio.api

/**
 * How much of a stream may be waiting in the device when the launcher asks for one.
 *
 * Said in the launcher's own terms, so the contract names nothing of whichever library answers it.
 * A provider maps these onto what its own backend calls them.
 *
 * It is a trade with no right answer. Everything already handed to the device is past the point of
 * no return: it plays at the level that was set when it was written, keeps sounding after a stop,
 * and sets how long the clock stands still after a seek. Shallower is more responsive and underruns
 * sooner, and an underrun is worse than the lag it removes.
 */
public enum class AudioLatency {
    /**
     * As shallow as the device will take.
     *
     * For sound that has to be heard with the thing that caused it, a press or a step, where
     * nothing is reading the stream for its timing and a dropout costs one short sound.
     */
    Low,

    /**
     * What a picture wants.
     *
     * Deep enough not to underrun under load, shallow enough that a volume change is heard when it
     * is made rather than a buffer later. A player's clock rides on this stream, so the depth is
     * also how long the picture waits after a seek.
     */
    Balanced,

    /**
     * For a standalone track.
     *
     * It has no picture to stay in step with and every reason never to underrun, so it may buffer
     * as deeply as the server allows.
     */
    Relaxed,
}
