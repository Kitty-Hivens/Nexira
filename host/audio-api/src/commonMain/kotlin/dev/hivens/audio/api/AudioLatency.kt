package dev.hivens.audio.api

/**
 * How much audio a stream may buffer in the device. Buffered audio still plays at its old volume and after a stop,
 * and delays a seek. Lower latency responds faster and underruns sooner.
 */
public enum class AudioLatency {
    /** The smallest buffer the device takes. For interface sounds that must match their cause. */
    Low,

    /** For video: no underrun under load, and volume changes heard at once. Also the picture's wait after a seek. */
    Balanced,

    /** For music without a picture: as deep as the sound server allows. */
    Relaxed,
}
