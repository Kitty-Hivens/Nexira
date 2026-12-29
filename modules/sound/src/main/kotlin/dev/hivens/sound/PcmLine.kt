package dev.hivens.sound

/**
 * Where the mixer's stream leaves: a device or a sound server, open at [rate] frames a second, two channels.
 *
 * Written from the mixer's thread alone.
 */
interface PcmLine : AutoCloseable {
    /** Frames a second the line was opened at, which the mixer makes its stream at. */
    val rate: Int

    /**
     * Hands over [frames] frames of [samples], left then right, every sample between -1 and 1, and returns once the
     * line has taken them: the mixer's pacing.
     *
     * @throws Exception where the line has died, which the mixer answers by closing it and opening another later.
     */
    fun write(samples: FloatArray, frames: Int)

    /** Stops the line while nothing plays, so an idle mixer costs nothing. */
    fun pause()

    /** Starts it again after [pause]. */
    fun resume()

    /** Lets the line go. Never throws, and frees a [write] in flight. */
    override fun close()
}

/** Opens the mixer's [PcmLine], or answers null where there is no line to be had on this machine. */
fun interface PcmLineOpener {
    /** A line at [rate] frames a second if the device takes it, at its own rate otherwise, or null. */
    fun open(rate: Int): PcmLine?
}
