package dev.hivens.backgrounds.skinema

import dev.hivens.playback.api.Picture
import dev.hivens.playback.api.Playback
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.file.Path

/**
 * The clip of a video wallpaper that has sound, for as long as it is drawn, and made by whatever draws it. On its own it is
 * a sound beside the channel. While it is [link]ed to the player it is what the channel plays.
 *
 * [playback] follows the clip and is closed by the channel. [setVolume] is the clip's own volume, and [persist] is told of
 * a volume set from a player.
 */
internal class WallpaperClip(
    val file: Path,
    val playback: () -> Playback,
    private val setVolume: (Float) -> Unit,
    val persist: (Float) -> Unit,
    volume: Float,
    /** A picture of the clip, for a file that carries no cover, once there is one. */
    val picture: StateFlow<Picture?>,
) {
    private val level = MutableStateFlow(volume)
    val volume: StateFlow<Float> = level.asStateFlow()
    private var quiet = false

    init {
        setVolume(volume)
    }

    /** Sets how loud it is. While another player has the channel it is heard once this one has it back. */
    @Synchronized
    fun setLevel(volume: Float) {
        level.value = volume.coerceIn(0f, 1f)
        if (!quiet) setVolume(level.value)
    }

    /** Without the channel its picture goes on and its sound does not. */
    @Synchronized
    fun hush(quiet: Boolean) {
        this.quiet = quiet
        setVolume(if (quiet) 0f else level.value)
    }

    /** Links it to the player until the answer is closed. */
    fun link(): AutoCloseable {
        shown.value = this
        return AutoCloseable {
            val _ = shown.compareAndSet(this, null)
            // Last, so nothing said to the clip as it leaves the channel keeps it quiet.
            hush(false)
        }
    }

    companion object {
        private val shown = MutableStateFlow<WallpaperClip?>(null)
        val linked: StateFlow<WallpaperClip?> = shown.asStateFlow()
    }
}
