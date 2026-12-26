package dev.hivens.backgrounds.skinema

import dev.hivens.playback.api.Picture
import dev.hivens.playback.api.Playback
import dev.hivens.player.api.RepeatMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.file.Path

/**
 * The clip of a video wallpaper that has sound, for as long as it is drawn, and made by whatever draws it. On its own it is
 * a sound beside the channel. While a [WallpaperLink] has it, it is what the channel plays.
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
    loops: Boolean = true,
) {
    /** Whether the lap goes round, as its settings say until a player says otherwise. */
    val repeat = MutableStateFlow(repeatOf(loops))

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

    /** Says how the settings have it, when they change. */
    fun setLoops(loops: Boolean) {
        repeat.value = repeatOf(loops)
    }

    private fun repeatOf(loops: Boolean) = if (loops) RepeatMode.One else RepeatMode.Off

    /** Without the channel its picture goes on and its sound does not. */
    @Synchronized
    fun hush(quiet: Boolean) {
        this.quiet = quiet
        setVolume(if (quiet) 0f else level.value)
    }
}

/**
 * The link of one wallpaper to the player, from its first clip until it is closed. A clip made anew for a setting takes the
 * place of the one before it with no moment between them that has none, which would be the wallpaper leaving the channel.
 */
internal class WallpaperLink : AutoCloseable {
    private var clip: WallpaperClip? = null

    fun show(next: WallpaperClip) {
        if (next === clip) return
        clip = next
        shown.value = next
    }

    override fun close() {
        val last = clip ?: return
        clip = null
        val _ = shown.compareAndSet(last, null)
        // Last, so nothing said to the clip as it leaves the channel keeps it quiet.
        last.hush(false)
    }

    companion object {
        private val shown = MutableStateFlow<WallpaperClip?>(null)

        /** The clip that is linked now. */
        val linked: StateFlow<WallpaperClip?> = shown.asStateFlow()
    }
}
