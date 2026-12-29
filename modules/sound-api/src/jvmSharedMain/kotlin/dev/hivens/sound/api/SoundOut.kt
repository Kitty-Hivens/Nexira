package dev.hivens.sound.api

import java.util.ServiceLoader

/**
 * Where a module's sounds are played: mixed with every other module's into one stream, at the volume the person
 * set, and quiet while the window is away or a game runs.
 *
 * Every member returns at once and may be called from any thread, a press handler or a frame callback included. A
 * sound that cannot be played now is dropped, never queued for later.
 */
interface SoundOut {
    /**
     * Plays [clip] once. [gain] scales it, 1 as it was made. [pan] places it from -1, the left, to 1, the right.
     * [pitch] plays it faster and higher above 1, slower and lower below.
     */
    fun play(clip: SoundClip, gain: Float = 1f, pan: Float = 0f, pitch: Float = 1f)

    /**
     * Plays [clip] round and round from now until the loop is closed, starting at [gain] and [pan]. Its gain and pan
     * glide to what they are set to, so a loop set every frame changes smoothly.
     */
    fun loop(clip: SoundClip, gain: Float = 1f, pan: Float = 0f): SoundLoop

    companion object {
        /** An output that plays nothing. */
        val Silent: SoundOut = object : SoundOut {
            override fun play(clip: SoundClip, gain: Float, pan: Float, pitch: Float) = Unit
            override fun loop(clip: SoundClip, gain: Float, pan: Float): SoundLoop = SoundLoop.Silent
            override fun toString(): String = "SoundOut.Silent"
        }

        /** The provider on the class path, or [Silent] where the assembly brings none. */
        val found: SoundOut by lazy {
            ServiceLoader.load(SoundOut::class.java, SoundOut::class.java.classLoader).firstOrNull() ?: Silent
        }
    }
}

/** A clip playing round and round, see [SoundOut.loop]. Closing it fades it out and lets it go. */
interface SoundLoop : AutoCloseable {
    /** How loud it is, 1 as the clip was made. It glides to a new value. */
    var gain: Float

    /** Where it stands, from -1, the left, to 1, the right. It glides to a new value. */
    var pan: Float

    /** Fades it out and lets it go. Closing it again does nothing. */
    override fun close()

    companion object {
        /** A loop that plays nothing. */
        val Silent: SoundLoop = object : SoundLoop {
            override var gain: Float
                get() = 0f
                set(_) = Unit
            override var pan: Float
                get() = 0f
                set(_) = Unit

            override fun close() = Unit
            override fun toString(): String = "SoundLoop.Silent"
        }
    }
}
