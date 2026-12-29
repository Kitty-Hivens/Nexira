package dev.hivens.media.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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

/**
 * What a video is opened as, where nobody watches it yet. One left before stands or plays as it was left, and as [paused] says
 * where it is asked for [anew].
 */
internal data class Opening(val url: String, val file: Path, val sound: Boolean, val paused: Boolean, val loop: Boolean, val name: String, val anew: Boolean = false, val quick: Boolean = false)

/**
 * One file of a video, which has several where it comes in several qualities. [sound] is whether it is opened with its sound,
 * and [quick] whether with the quicker drawing, which an open one cannot be told.
 */
internal data class ViewedFile(val url: String, val sound: Boolean, val file: Path, val quick: Boolean = false) {
    fun sameVideo(other: ViewedFile) = url == other.url && sound == other.sound
}

/** A video somebody watches with controls, opened as [want] says. [aside] as it was left, see [stepAside]. */
internal class Viewing(val file: ViewedFile, val video: Video, val previews: Previews, want: PlaybackWant, aside: Boolean = false) {
    /** Whether its end is its start again, as the person last said. */
    var loop: Boolean by mutableStateOf(want.loop)
        private set

    fun repeat(on: Boolean) {
        loop = on
        video.playback.setLoop(on)
    }

    /** Whether it stands because the person went on to another one, and not because they paused it. */
    var aside: Boolean = aside
        private set

    /** Whether it was last told to stand. Until it is open this is all there is to tell it by. */
    private var paused = want.paused
    private val phase: PlaybackPhase get() = video.playback.state.value.phase

    /** Whether it stands, which its phase does not show until it is open. */
    val stands: Boolean get() = phase == PlaybackPhase.Paused || phase == PlaybackPhase.Opening && paused

    private fun play() {
        paused = false
        video.playback.play()
    }

    private fun pause() {
        paused = true
        video.playback.pause()
    }

    /** Another one is turned to, and this one stands meanwhile, since its page may show it again. */
    fun stepAside() {
        if (stands || phase == PlaybackPhase.Failed) return
        aside = true
        if (phase != PlaybackPhase.Ended) pause()
    }

    /** It is turned back to, and plays where it only stood for another. */
    fun comeBack() {
        if (!aside) return
        aside = false
        play()
    }

    /** It is asked for, and plays however it stood. */
    fun begin() {
        aside = false
        if (stands || phase == PlaybackPhase.Ended) play()
    }

    /** The person plays or pauses it, and from now on it stands by that alone. */
    fun toggle() {
        aside = false
        if (stands || phase == PlaybackPhase.Ended || phase == PlaybackPhase.Failed) play() else pause()
    }
}

/**
 * The videos watched with controls, one for each address however many places show it: going from the page to the full
 * screen and back moves nothing, since it is the same one. It is closed when the last place lets go of it. One opened again
 * goes on from where it was left, and another file of it from where the first one is.
 */
internal class Viewings(private val engine: VideoEngine? = VideoEngine.found, private val clock: () -> Long = System::nanoTime) {
    private class Held(val viewing: Viewing, var places: Int = 0)
    private data class Left(val positionMs: Long, val paused: Boolean, val loop: Boolean, val rate: Float, val aside: Boolean)

    private val held = HashMap<ViewedFile, Held>()
    private val left = HashMap<Pair<String, Boolean>, Left>()
    private val level = MutableStateFlow(Sound())
    val sound: StateFlow<Sound> = level.asStateFlow()

    /** The viewing of what [opening] names, or null in a build that shows no video. Give it back with [release]. */
    @Synchronized
    fun take(opening: Opening): Viewing? {
        val engine = engine ?: return null
        val file = ViewedFile(opening.url, opening.sound, opening.file, opening.quick)
        val place = held.getOrPut(file) { Held(open(engine, file, opening)) }
        place.places++
        return place.viewing
    }

    @Synchronized
    fun release(viewing: Viewing) {
        val place = held[viewing.file]?.takeIf { it.viewing === viewing } ?: return
        if (--place.places > 0) return
        held.remove(viewing.file)
        // Where another file of it has taken over, that one is where the video is.
        if (held.keys.none(viewing.file::sameVideo)) leftAt(viewing)?.let { left[viewing.file.url to viewing.file.sound] = it }
        viewing.previews.close()
        viewing.video.close()
    }

    /** From what is set now and not from what was last drawn: a wheel turns several times in a frame. */
    @Synchronized
    fun changeSound(change: (Sound) -> Sound) {
        level.value = change(level.value)
        held.values.forEach { it.viewing.video.playback.setVolume(level.value.heard) }
    }

    /** Nothing for one that is over: it begins anew. */
    private fun leftAt(viewing: Viewing): Left? {
        val state = viewing.video.playback.state.value
        if (state.phase == PlaybackPhase.Ended || state.phase == PlaybackPhase.Failed) return null
        return Left(state.playhead.at(clock()), viewing.stands, viewing.loop, state.playhead.rate, viewing.aside)
    }

    private fun open(engine: VideoEngine, file: ViewedFile, opening: Opening): Viewing {
        val gone = left.remove(file.url to file.sound)?.let { if (opening.anew) it.copy(paused = opening.paused, aside = false) else it }
        val before = gone ?: held.values.firstOrNull { file.sameVideo(it.viewing.file) }?.viewing?.let(::leftAt)
        val source = PlaybackSource.File(opening.file)
        val want = PlaybackWant(
            paused = before?.paused ?: opening.paused,
            volume = level.value.heard,
            loop = before?.loop ?: opening.loop,
            name = opening.name,
            startMs = before?.positionMs ?: 0L,
            rate = before?.rate ?: 1f,
        )
        return Viewing(file, engine.open(source, want, opening.sound, opening.quick), Previews(engine.stills(source)), want, before?.aside == true)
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

/** The viewing of [url], fetched into [file], or null in a build that shows no video. For [anew] see [Opening]. */
@Composable
internal fun rememberViewing(url: String, file: Path, sound: Boolean, paused: Boolean, loop: Boolean, anew: Boolean, quick: Boolean): Viewing? {
    val viewings = rememberScopedSource(ViewingsKey).valueOrNull() ?: return null
    val name = strings(MediaApi.ID).text("videoStream")
    return remember(viewings, url, file, sound, quick) { Holding(viewings, Opening(url, file, sound, paused, loop, name, anew, quick)) }.viewing
}
