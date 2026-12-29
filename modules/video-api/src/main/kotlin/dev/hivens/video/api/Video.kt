package dev.hivens.video.api

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.hivens.playback.api.Playback
import dev.hivens.playback.api.PlaybackPhase
import dev.hivens.playback.api.PlaybackSource
import dev.hivens.playback.api.PlaybackWant
import dev.hivens.raster.api.Raster
import dev.hivens.raster.api.RasterSize
import kotlinx.coroutines.flow.StateFlow
import java.util.ServiceLoader

/** Opens a [Video]. Provided by a module on the class path, `video-skinema` in the launcher. */
interface VideoEngine {
    /**
     * Opens [source] and returns at once. What cannot be opened is a video whose playback [PlaybackPhase.Failed], never a
     * throw. Without [sound] the desktop is not told of a stream that is never heard. With [quick] the picture is drawn the
     * quicker way an engine has and does not vouch for on every graphics card. One without such a way draws as ever.
     */
    fun open(source: PlaybackSource, want: PlaybackWant = PlaybackWant(), sound: Boolean = true, quick: Boolean = false): Video

    /** Looks into [source] beside whatever plays it. Opened by the first question, and closed by whoever asked for it. */
    fun stills(source: PlaybackSource): VideoStills

    companion object {
        /** The provider on the class path, or null in a build without one, which shows no video. */
        val found: VideoEngine? by lazy {
            ServiceLoader.load(VideoEngine::class.java, VideoEngine::class.java.classLoader).firstOrNull()
        }
    }
}

/** A [playback] and its picture. Close this and not the playback. */
interface Video : AutoCloseable {
    val playback: Playback

    /** The picture's size as it is seen, or null until there is one. */
    val size: StateFlow<RasterSize?>

    /** Whether the picture is decoded by the machine's own decoder, as of now: one that gives up leaves it to the processor. */
    val hardware: Boolean

    /** Whether the picture on screen was drawn the quicker way, as of now: a picture it does not take is drawn as ever. */
    val quick: Boolean

    /**
     * The picture in the middle of its bounds, whole, or covering them with [fill] and cut at the edges. It draws nothing
     * until there is a picture and where it fails, so what lies under it shows. While nobody draws it a video that can be
     * heard goes on without its picture, and a silent one stands. Draw it in one place at a time.
     */
    @Composable
    fun Picture(modifier: Modifier, fill: Boolean)

    /** A small copy of the picture on screen, [edge] at its longer side, or null until there is one. For its colours. */
    suspend fun glance(edge: Int): Raster?
}

/** Pictures of a video by their position. Closing it ends a question under way. */
interface VideoStills : AutoCloseable {
    /**
     * The picture that stands at or a little before [positionMs], no larger than [edge] a side, or null where there is none.
     * It takes a moment, so cancel a question nobody waits for any more.
     */
    suspend fun at(positionMs: Long, edge: Int): Raster?
}
