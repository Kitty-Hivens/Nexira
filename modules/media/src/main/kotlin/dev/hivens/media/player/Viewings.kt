package dev.hivens.media.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.remember
import dev.hivens.i18n.api.strings
import dev.hivens.media.api.MediaApi
import dev.hivens.playback.api.PlaybackPhase
import dev.hivens.playback.api.PlaybackSource
import dev.hivens.playback.api.PlaybackWant
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.video.api.Video
import dev.hivens.video.api.VideoEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.file.Path

/** How loud the videos are, one level for all of them. */
internal data class Sound(val volume: Float = 1f, val muted: Boolean = false) {
    val heard: Float get() = if (muted) 0f else volume

    /** Louder or, below zero, quieter by [step] than what is heard. */
    fun turned(step: Float): Sound = Sound((heard + step).coerceIn(0f, 1f))

    /** Silence, or back to what was heard before it, and to a half where that was silence too. */
    fun toggled(): Sound = if (heard > 0f) copy(muted = true) else Sound(volume.takeIf { it > 0f } ?: 0.5f)
}

/** How a control asks for another level: by what makes it of the one set. */
internal typealias ChangeSound = ((Sound) -> Sound) -> Unit

/** What a video is opened as, where nobody watches it yet. */
internal data class Opening(val url: String, val file: Path, val sound: Boolean, val paused: Boolean, val loop: Boolean, val name: String)

/** A video somebody watches with controls. */
internal class Viewing(val key: Any, val video: Video, val previews: Previews)

/**
 * The videos watched with controls, one for each address however many places show it: going from the page to the full
 * screen and back moves nothing, since it is the same one. It is closed when the last place lets go of it, and one opened
 * again goes on from where it was left.
 */
internal class Viewings(private val engine: VideoEngine? = VideoEngine.found, private val clock: () -> Long = System::nanoTime) {
    private class Held(val viewing: Viewing, var places: Int = 0)
    private data class Left(val positionMs: Long, val paused: Boolean)

    private val held = HashMap<Any, Held>()
    private val left = HashMap<Any, Left>()
    private val level = MutableStateFlow(Sound())
    val sound: StateFlow<Sound> = level.asStateFlow()

    /** The viewing of what [opening] names, or null in a build that shows no video. Give it back with [release]. */
    @Synchronized
    fun take(opening: Opening): Viewing? {
        val engine = engine ?: return null
        val key = opening.url to opening.sound
        val place = held.getOrPut(key) { Held(open(engine, key, opening)) }
        place.places++
        return place.viewing
    }

    @Synchronized
    fun release(viewing: Viewing) {
        val place = held[viewing.key]?.takeIf { it.viewing === viewing } ?: return
        if (--place.places > 0) return
        held.remove(viewing.key)
        val state = viewing.video.playback.state.value
        if (state.phase != PlaybackPhase.Ended && state.phase != PlaybackPhase.Failed) {
            left[viewing.key] = Left(state.playhead.at(clock()), paused = state.phase == PlaybackPhase.Paused)
        }
        viewing.previews.close()
        viewing.video.close()
    }

    /** From what is set now and not from what was last drawn: a wheel turns several times in a frame. */
    @Synchronized
    fun changeSound(change: (Sound) -> Sound) {
        level.value = change(level.value)
        held.values.forEach { it.viewing.video.playback.setVolume(level.value.heard) }
    }

    private fun open(engine: VideoEngine, key: Any, opening: Opening): Viewing {
        val before = left.remove(key)
        val source = PlaybackSource.File(opening.file)
        val want = PlaybackWant(
            paused = before?.paused ?: opening.paused,
            volume = level.value.heard,
            loop = opening.loop,
            name = opening.name,
            startMs = before?.positionMs ?: 0L,
        )
        return Viewing(key, engine.open(source, want, opening.sound), Previews(engine.stills(source)))
    }
}

/**
 * Holds a viewing for as long as it is remembered. A [RememberObserver], since the video starts as it is opened, during
 * composition: one abandoned before it applies never runs its effects, and nothing else would let go of it.
 */
private class Holding(private val viewings: Viewings, opening: Opening) : RememberObserver {
    val viewing: Viewing? = viewings.take(opening)

    override fun onRemembered() = Unit
    override fun onForgotten() = release()
    override fun onAbandoned() = release()
    private fun release() {
        viewing?.let(viewings::release)
    }
}

/** The viewing of [url], fetched into [file], and where its sound is set, or null in a build that shows no video. */
@Composable
internal fun rememberViewing(url: String, file: Path, sound: Boolean, paused: Boolean, loop: Boolean): Pair<Viewing, Viewings>? {
    val viewings = rememberScopedSource(ViewingsKey).valueOrNull() ?: return null
    val name = strings(MediaApi.ID).text("videoStream")
    val holding = remember(viewings, url, file, sound) { Holding(viewings, Opening(url, file, sound, paused, loop, name)) }
    return holding.viewing?.let { it to viewings }
}
