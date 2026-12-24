package dev.hivens.playback.skinema

import dev.hivens.audio.api.AudioLatency
import dev.hivens.audio.api.AudioOutput
import dev.hivens.audio.api.AudioRole
import dev.hivens.audio.api.AudioStream
import dev.hivens.audio.skinema.SkinemaGate
import dev.hivens.audio.skinema.forSkinema
import dev.hivens.playback.api.Playback
import dev.hivens.playback.api.PlaybackEngine
import dev.hivens.playback.api.PlaybackSource
import dev.hivens.playback.api.PlaybackWant
import dev.hivens.skinema.libav.MediaInput
import dev.hivens.skinema.playback.soundPlayback
import dev.hivens.skinema.player.VideoPlayer

/** Found by the playback API through its service registration, so nothing names it. */
class SkinemaEngine : PlaybackEngine {
    override fun open(source: PlaybackSource, want: PlaybackWant): Playback = soundPlayback(source, want, ::openPlayer)
}

/** Skinema's player on a stream of the launcher's own output, as deep as the server gives: nothing here waits on a press. */
private fun openPlayer(input: MediaInput, want: PlaybackWant): VideoPlayer {
    check(SkinemaGate.enabled) { "skinema is switched off" }
    val sink = AudioOutput.found.open(AudioStream(AudioRole.Music, AudioLatency.Relaxed, want.name))
    return try {
        VideoPlayer(
            input = input,
            loop = want.loop,
            audio = true,
            sink = sink?.forSkinema(),
            startPaused = want.paused,
            volume = want.volume,
        )
    } catch (e: Throwable) {
        // The player closes the sink it was given, and there is no player.
        sink?.close()
        throw e
    }
}
