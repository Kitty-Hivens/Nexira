package dev.hivens.audio.api

import dev.hivens.skinema.audio.PcmSink
import java.util.ServiceLoader

/**
 * Where a decoder's sound leaves the launcher.
 *
 * What it answers with is the seam the decoder already has, so nothing is wrapped on the way:
 * skinema's player takes a [PcmSink] and pushes interleaved PCM through it instead of opening a
 * line of its own.
 *
 * What a provider buys the caller, over the line a decoder would open for itself, is that the
 * stream is the launcher's: one row in the system mixer under the launcher's own name and icon,
 * one connection to the sound server however many things are playing, a level that is the stream's
 * on the server's graph rather than a gain mixed into samples on their way into a buffer, a depth
 * the caller chose, and a role the desktop can act on.
 */
public fun interface AudioOutput {
    /**
     * A stream for one track, or null to let the decoder open its own line.
     *
     * Null is an ordinary answer at every step: a machine with no device, a backend that will not
     * load its system library, a stream the server refuses. Sound is the feature and identity in
     * the mixer is the improvement, so losing the second must never cost the first.
     *
     * The caller owns what it is given and closes it. A stream per track is the shape both sides
     * expect: a connection to the server is the provider's and lasts, a stream on it is one track's
     * and does not. It also means what a stream says about itself is settled when it is made and
     * not changed after, which is what every backend here allows.
     */
    public fun open(want: AudioStream): PcmSink?

    public companion object {
        /**
         * An output that opens nothing, for a build with no provider and for a test.
         *
         * Answering null is the contract's own "open your own line", so a decoder handed this
         * behaves exactly as one handed nothing.
         */
        public val None: AudioOutput = AudioOutput { null }

        /**
         * The provider's output, found on the class path, or [None] where no provider is there.
         *
         * The contract finds its implementation itself, so a caller names this API and nothing
         * else: no service to resolve, no key to read, nothing in an application to hand it over.
         * A provider registers its implementation as a service of this interface and is found the
         * first time anything asks. Never null, so a caller has nothing to branch on, and a build
         * with no provider plays through each decoder's own line, which is what [None] means.
         */
        public val found: AudioOutput by lazy {
            ServiceLoader.load(AudioOutput::class.java, AudioOutput::class.java.classLoader).firstOrNull() ?: None
        }
    }
}
