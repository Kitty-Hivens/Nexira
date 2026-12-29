package dev.hivens.audio.skinema

import dev.hivens.audio.api.AudioOutput
import dev.hivens.audio.api.AudioStream
import dev.hivens.skinema.libav.HwAccel
import dev.hivens.skinema.libav.MediaInput
import dev.hivens.skinema.player.VideoPlayer
import dev.hivens.skinema.player.WhenUnwatched

/**
 * Opens a skinema player of [input]. With [sound] it is heard on a stream of the launcher's own output, and where there is
 * no output on a line skinema opens itself. The player closes the stream.
 *
 * Throws where skinema is switched off and where its natives do not load, a [LinkageError] then. A file it cannot read is
 * no throw but a player that fails.
 */
fun openSkinema(
    input: MediaInput,
    sound: AudioStream?,
    loop: Boolean = false,
    paused: Boolean = false,
    volume: Float = 1f,
    hardware: HwAccel = HwAccel.AUTO,
    unwatched: WhenUnwatched = WhenUnwatched.FollowSound,
): VideoPlayer {
    check(SkinemaGate.enabled) { "skinema is switched off" }
    val sink = sound?.let { AudioOutput.found.open(it) }
    return try {
        VideoPlayer(
            input = input,
            loop = loop,
            audio = sound != null,
            sink = sink?.forSkinema(),
            hardware = hardware,
            unwatched = unwatched,
            startPaused = paused,
            volume = volume,
        )
    } catch (e: Throwable) {
        // There is no player to close it.
        sink?.close()
        throw e
    }
}
