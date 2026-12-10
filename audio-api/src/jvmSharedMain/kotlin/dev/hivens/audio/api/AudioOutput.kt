package dev.hivens.audio.api

import dev.hivens.skinema.audio.PcmSink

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
 * on the server's graph rather than a gain mixed into samples on their way into a buffer, and a
 * depth the caller chose rather than whatever a fallback picked.
 */
public fun interface AudioOutput {
    /**
     * A stream for one track, or null to let the decoder open its own line.
     *
     * [latency] is how deep it may buffer. [mediaName] is what the stream says it is playing, which
     * a mixer shows under the launcher's own name: a track's title where there is one, a phrase in
     * the launcher's words where the sound has no title of its own, and null to say nothing. It is
     * read by a person in their own desktop's volume panel, so a caller that passes one passes it
     * translated.
     *
     * Null is an ordinary answer at every step: a machine with no device, a backend that will not
     * load its system library, a stream the server refuses. Sound is the feature and identity in
     * the mixer is the improvement, so losing the second must never cost the first.
     *
     * The caller owns what it is given and closes it. A stream per track is the shape both sides
     * expect: a connection to the server is the provider's and lasts, a stream on it is one track's
     * and does not. It also means a name is settled when the stream is made and not renamed after,
     * which is what every backend here allows.
     *
     * The single abstract method is what lets a test supply an output as a lambda, so the
     * convenience below is a concrete overload rather than a default value.
     */
    public fun sink(latency: AudioLatency, mediaName: String?): PcmSink?

    /** A stream that says nothing of what it plays, for a caller with no title to give. */
    public fun sink(latency: AudioLatency): PcmSink? = sink(latency, null)

    /** A stream at the depth a picture wants, for callers that choose neither. */
    public fun sink(): PcmSink? = sink(AudioLatency.Balanced, null)

    public companion object {
        /**
         * An output that opens nothing, for a build with no provider and for a test.
         *
         * Answering null is the contract's own "open your own line", so a decoder handed this
         * behaves exactly as one handed nothing.
         */
        public val None: AudioOutput = AudioOutput { _, _ -> null }
    }
}
