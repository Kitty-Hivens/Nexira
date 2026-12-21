package dev.hivens.audio.api

import dev.hivens.skinema.audio.PcmSink
import java.util.ServiceLoader

/**
 * The audio output for decoders. It returns skinema's [PcmSink], so a player pushes interleaved PCM into it instead of
 * opening its own line. Through a provider the stream appears in the system mixer under the launcher's name and icon,
 * shares one server connection, and carries its volume, latency and role.
 */
public fun interface AudioOutput {
    /**
     * Opens a stream for one track, or returns null, and the decoder then opens its own line. Null is normal: no device,
     * no system library, or a refused stream. The caller closes the stream. Its properties are fixed at opening.
     */
    public fun open(want: AudioStream): PcmSink?

    public companion object {
        /** Always returns null, so each decoder opens its own line. For builds without a provider and for tests. */
        public val None: AudioOutput = AudioOutput { null }

        /** The provider on the class path, or [None] where the assembly brings none. Never null. */
        public val found: AudioOutput by lazy {
            ServiceLoader.load(AudioOutput::class.java, AudioOutput::class.java.classLoader).firstOrNull() ?: None
        }
    }
}
