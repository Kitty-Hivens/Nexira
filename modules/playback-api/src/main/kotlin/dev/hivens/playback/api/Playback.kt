package dev.hivens.playback.api

import kotlinx.coroutines.flow.StateFlow
import java.nio.file.Path
import java.util.ServiceLoader

/** Opens a [Playback]. Provided by a module on the class path, `playback-skinema` in the launcher. */
interface PlaybackEngine {
    /** Opens [source] and returns at once. What cannot be opened is a playback that [PlaybackPhase.Failed], never a throw. */
    fun open(source: PlaybackSource, want: PlaybackWant = PlaybackWant()): Playback

    companion object {
        /** The provider on the class path, or null in a build without one, which plays nothing. */
        val found: PlaybackEngine? by lazy {
            ServiceLoader.load(PlaybackEngine::class.java, PlaybackEngine::class.java.classLoader).firstOrNull()
        }
    }
}

/** What is played. */
sealed interface PlaybackSource {
    data class File(val path: Path) : PlaybackSource
}

/** How a playback starts. */
data class PlaybackWant(
    /** Whether it stands at the start until [Playback.play]. No sound leaves before that. */
    val paused: Boolean = false,
    /** 0 to 1. */
    val volume: Float = 1f,
    /** Whether the end is the start again. */
    val loop: Boolean = false,
    /** What its stream is called in the desktop's volume mixer, for as long as it is open. Pass it translated. */
    val name: String? = null,
    /** Where it starts. Nothing before it is shown or heard. */
    val startMs: Long = 0L,
    /** How fast it goes, as [Playback.setRate] says. */
    val rate: Float = 1f,
)

/**
 * One thing playing, on one sound stream. Every member may be called from any thread and returns at once, and [state]
 * follows. Close it to give the stream back.
 */
interface Playback : AutoCloseable {
    val state: StateFlow<PlaybackState>

    /** Starts, goes on after a pause, or plays again from the start after the end. */
    fun play()

    /** Stands where it is. Nothing on a live source. */
    fun pause()

    /** Goes to [positionMs], held to the duration, playing or paused as it was, and paused after the end. Nothing on a live source. */
    fun seek(positionMs: Long)

    /** 0 to 1. */
    fun setVolume(volume: Float)

    /** Whether the end is the start again. It applies from the next end. */
    fun setLoop(loop: Boolean)

    /** How fast it goes, 1 for as it was made, with the pitch kept. Held to what is still understood, [RATES]. */
    fun setRate(rate: Float)

    /**
     * Plays [source] in place of what plays now, as loud and with the same [setLoop], after a short gap. It is
     * paused if this was paused, and plays otherwise.
     */
    fun load(source: PlaybackSource)

    companion object {
        /** What [setRate] is held to. */
        val RATES: ClosedFloatingPointRange<Float> = 0.5f..4f
    }
}
