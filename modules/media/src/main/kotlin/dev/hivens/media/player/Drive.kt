package dev.hivens.media.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import dev.hivens.playback.api.Playback
import dev.hivens.playback.api.PlaybackPhase
import dev.hivens.playback.api.PlaybackState
import kotlinx.coroutines.delay

/** What the controls and the keys do to a playback. */
internal class Drive(private val playback: Playback, private val clock: () -> Long = System::nanoTime) {
    fun toggle() = when (playback.state.value.phase) {
        PlaybackPhase.Playing, PlaybackPhase.Opening -> playback.pause()
        PlaybackPhase.Paused, PlaybackPhase.Ended, PlaybackPhase.Failed -> playback.play()
    }

    fun pause() = playback.pause()

    fun seek(positionMs: Long) = playback.seek(positionMs)

    fun position(): Long = positionOf(playback.state.value, clock())

    /** From where it is going, so presses in a row add up. */
    fun skip(byMs: Long) = playback.seek(position() + byMs)
}

/** Where [state] is at [now], within its length. */
internal fun positionOf(state: PlaybackState, now: Long): Long =
    state.playhead.at(now).let { at -> state.durationMs?.let(at::coerceAtMost) ?: at }

/** The position of [state] as time passes, worked out and asked of nobody. Often enough for the thumb of a timeline to glide. */
@Composable
internal fun rememberPosition(state: PlaybackState): State<Long> {
    val position = remember { mutableLongStateOf(positionOf(state, System.nanoTime())) }
    LaunchedEffect(state.playhead, state.durationMs) {
        do {
            position.longValue = positionOf(state, System.nanoTime())
            delay(TICK_MS)
        } while (state.playhead.running)
    }
    return position
}

/** `4:07`, and `1:04:07` from an hour on. */
internal fun timeOf(positionMs: Long): String {
    val seconds = positionMs.coerceAtLeast(0L) / 1000
    val (h, m, s) = Triple(seconds / 3600, seconds / 60 % 60, seconds % 60)
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

private const val TICK_MS = 100L
