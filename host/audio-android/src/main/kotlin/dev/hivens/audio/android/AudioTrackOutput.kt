package dev.hivens.audio.android

import android.media.AudioAttributes
import dev.hivens.audio.api.AudioLatency
import dev.hivens.audio.api.AudioOutput
import dev.hivens.audio.api.AudioRole
import dev.hivens.audio.api.AudioStream
import dev.hivens.libsound.AudioSink

/**
 * The interface's sounds and the notices' on a phone. Music and video get no stream: what decodes them there opens a line of
 * its own, which holds the audio focus.
 */
class AudioTrackOutput : AudioOutput {
    override fun open(want: AudioStream): AudioSink? {
        val usage = when (want.role) {
            AudioRole.Interface -> AudioAttributes.USAGE_ASSISTANCE_SONIFICATION
            AudioRole.Notification -> AudioAttributes.USAGE_NOTIFICATION
            AudioRole.Music, AudioRole.Video -> return null
        }
        return AudioTrackSink(usage, low = want.latency == AudioLatency.Low)
    }
}
