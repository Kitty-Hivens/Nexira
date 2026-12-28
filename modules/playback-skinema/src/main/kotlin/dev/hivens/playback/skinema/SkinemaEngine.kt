package dev.hivens.playback.skinema

import dev.hivens.audio.api.AudioLatency
import dev.hivens.audio.api.AudioRole
import dev.hivens.audio.api.AudioStream
import dev.hivens.audio.skinema.openSkinema
import dev.hivens.playback.api.Playback
import dev.hivens.playback.api.PlaybackEngine
import dev.hivens.playback.api.PlaybackSource
import dev.hivens.playback.api.PlaybackWant
import dev.hivens.skinema.libav.HwAccel
import dev.hivens.skinema.playback.soundPlayback
import dev.hivens.skinema.player.WhenUnwatched

/** Found by the playback API through its service registration, so nothing names it. */
class SkinemaEngine : PlaybackEngine {
    override fun open(source: PlaybackSource, want: PlaybackWant): Playback = soundPlayback(source, want) { input, wanted ->
        // As deep as the server gives: nothing here waits on a press.
        val stream = AudioStream(AudioRole.Music, AudioLatency.Relaxed, wanted.name)
        // The picture of a video is not decoded, and at volume zero its time runs on all the same.
        openSkinema(input, stream, wanted.loop, wanted.paused, wanted.volume, HwAccel.OFF, WhenUnwatched.KeepTime)
            .apply { setPresenting(false) }
    }
}
