package dev.hivens.audio.api

import dev.hivens.libsound.AudioSink
import java.util.ServiceLoader

/**
 * The audio output. A caller pushes interleaved PCM into the [AudioSink] it returns. The stream appears in the system
 * mixer under the launcher's name and icon, shares one server connection, and carries its volume, latency and role.
 *
 * Ask the sink before relying on it: [AudioSink.accepts] for a format, [AudioSink.capabilities] for what the backend
 * can do, [AudioSink.latencyNanos] for the latency the server granted. A skinema player takes the sink through
 * `audio-skinema`.
 */
public fun interface AudioOutput {
    /**
     * Creates a stream, or returns null where there is none to be had: no device, no system library, or a refused
     * stream. A decoder then opens a line of its own. The caller opens the sink with a format and closes it. What
     * [want] says is fixed for the life of the stream.
     */
    public fun open(want: AudioStream): AudioSink?

    /**
     * Calls [handler] each time an output that was sounding goes away: headphones pulled out or switched off. What plays
     * goes on through whatever output is left, so whoever plays it decides whether to stop. Another output chosen in the
     * system's settings is not a loss. Comes on a thread of the provider's, and never from one that cannot tell.
     *
     * Closing what is returned ends it.
     */
    public fun onLost(handler: () -> Unit): AutoCloseable = AutoCloseable {}

    public companion object {
        /** Always returns null. For builds without a provider and for tests. */
        public val None: AudioOutput = AudioOutput { null }

        /** The provider on the class path, or [None] where the assembly brings none. Never null. */
        public val found: AudioOutput by lazy {
            ServiceLoader.load(AudioOutput::class.java, AudioOutput::class.java.classLoader).firstOrNull() ?: None
        }
    }
}
