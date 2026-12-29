package dev.hivens.video.skinema

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import dev.hivens.audio.api.AudioRole
import dev.hivens.audio.api.AudioStream
import dev.hivens.audio.skinema.openSkinema
import dev.hivens.playback.api.Playback
import dev.hivens.playback.api.PlaybackSource
import dev.hivens.playback.api.PlaybackWant
import dev.hivens.raster.api.Raster
import dev.hivens.raster.api.RasterSize
import dev.hivens.raster.api.turned
import dev.hivens.skinema.libav.MediaInput
import dev.hivens.skinema.picture.PlayerPicture
import dev.hivens.skinema.playback.videoPlayback
import dev.hivens.skinema.player.VideoPlayer
import dev.hivens.video.api.Video
import dev.hivens.video.api.VideoEngine
import dev.hivens.video.api.VideoStills
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlin.math.roundToInt

/** Found by the video API through its service registration, so nothing names it. */
class SkinemaVideos : VideoEngine {
    override fun open(source: PlaybackSource, want: PlaybackWant, sound: Boolean, quick: Boolean): Video = SkinemaVideo(source, want, sound, quick)
    override fun stills(source: PlaybackSource): VideoStills = SkinemaStills(source)
}

private class SkinemaVideo(source: PlaybackSource, want: PlaybackWant, private val sound: Boolean, private val planes: Boolean) : Video {
    /** Of the player there is now: a file the one before could not take is given another. */
    private val picture = MutableStateFlow<PlayerPicture?>(null)
    private val seen = MutableStateFlow<RasterSize?>(null)

    @Volatile
    private var closed = false
    override val size: StateFlow<RasterSize?> = seen.asStateFlow()
    override val hardware: Boolean get() = picture.value?.player?.hardwareActive == true
    override val quick: Boolean get() = picture.value?.fromPlanes == true
    override val playback: Playback = videoPlayback(source, want, ::openPlayer)

    private fun openPlayer(input: MediaInput, want: PlaybackWant): VideoPlayer {
        // The depth of a video by default: it is also how long the picture waits for its sound after a seek.
        val player = openSkinema(input, if (sound) AudioStream(AudioRole.Video, name = want.name) else null, want.loop, want.paused, want.volume)
        val next = PlayerPicture(player, planes)
        picture.getAndUpdate { next }?.close()
        // The player is opened on another thread and may come after the close.
        if (closed) next.close()
        return player
    }

    @Composable
    override fun Picture(modifier: Modifier, fill: Boolean) {
        val shown = picture.collectAsState().value ?: return
        LaunchedEffect(shown) {
            shown.follow { shown.size?.let { seen.value = RasterSize(it.width.roundToInt(), it.height.roundToInt()) } }
        }
        val failed by playback.state.collectAsState()
        if (shown.size == null || failed.failure != null) return
        Image(shown.painter, contentDescription = null, modifier.clipToBounds(), contentScale = if (fill) ContentScale.Crop else ContentScale.Fit)
    }

    override suspend fun glance(edge: Int): Raster? {
        val shown = picture.value ?: return null
        val pixels = shown.pixels() ?: return null
        return reduced(pixels.width, pixels.height, pixels.rgba, edge).turned(shown.player.rotationDegrees)
    }

    override fun close() {
        closed = true
        playback.close()
        picture.value?.close()
    }
}
