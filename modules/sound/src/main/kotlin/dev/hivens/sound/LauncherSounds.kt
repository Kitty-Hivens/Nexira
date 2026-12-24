package dev.hivens.sound

import dev.hivens.sound.api.SoundOut

/**
 * The launcher's one mixer, found by the sound API through its service registration. Silent until the module says how loud the
 * person wants it, and a mixer that is silent opens no stream.
 */
class LauncherSounds : SoundOut by mixer {
    internal companion object {
        /** What the desktop's mixer shows the stream as, in the person's language. */
        @Volatile
        var name: () -> String? = { null }

        val mixer: SoundMixer by lazy { SoundMixer(audioLines(named = { name() })).apply { volume = 0f } }
    }
}
