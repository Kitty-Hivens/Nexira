package dev.hivens.backgrounds.skinema

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.painter.Painter
import dev.hivens.audio.api.AudioLatency
import dev.hivens.audio.api.AudioOutput
import dev.hivens.audio.api.AudioRole
import dev.hivens.audio.api.AudioStream
import dev.hivens.audio.skinema.forSkinema
import dev.hivens.background.api.BackgroundLoopMode
import dev.hivens.background.api.WallpaperScene
import dev.hivens.playback.api.Picture
import dev.hivens.player.api.PlayerKeys
import dev.hivens.raster.api.Raster
import dev.hivens.scope.rememberScopedSource
import dev.hivens.skinema.compose.RgbaPixels
import dev.hivens.skinema.compose.VideoFrameHolder
import dev.hivens.skinema.compose.rememberPlayerState
import dev.hivens.skinema.libav.HwAccel
import dev.hivens.skinema.libav.MediaInput
import dev.hivens.skinema.playback.asPlayback
import dev.hivens.skinema.player.VideoPlayer
import dev.hivens.skinema.player.WhenUnwatched
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.nio.file.Path
import kotlin.io.path.nameWithoutExtension

private val log = LoggerFactory.getLogger(Clip::class.java)

/** Where a clip's frames are copied and waited for. A wait holds a thread, so they are few and apart from the rest of the IO. */
private val pumps = Dispatchers.IO.limitedParallelism(4, "wallpaper-frames")

/** How long one wait for the player lasts before it is taken again. A change ends it at once. */
private const val WAIT_NANOS = 1_000_000_000L

/** How often it is asked where the clip got to. The question goes to the sound server, and the answer is needed roughly. */
private const val POSITION_ASKED_NANOS = 1_000_000_000L

/** What a player cannot be told once it is made. Another of these is another player. */
private data class Opened(val file: Path, val audio: Boolean, val linked: Boolean, val hardware: Boolean)

/**
 * A player over one wallpaper and the frames it is drawn from.
 *
 * A [RememberObserver], since the player starts as it is made, during composition: one abandoned before it applies never runs
 * its effects, and nothing else would close it.
 */
private class Clip(opened: Opened, loop: Boolean, speed: Float) : RememberObserver {
    /** Null where the natives do not load or the file does not open. */
    val player: VideoPlayer? = open(opened, loop)?.also { it.setRate(speed) }
    val frames = VideoFrameHolder()
    private var released = false

    /** Takes the player's latest frame, and whether there was one. Copies it, so not on the thread that draws. */
    @Synchronized
    fun take(): Boolean = !released && player != null && frames.update(player)

    @Synchronized
    fun pixels(): RgbaPixels? = if (released) null else frames.copyPixels()

    override fun onRemembered() = Unit
    override fun onForgotten() = release()
    override fun onAbandoned() = release()

    @Synchronized
    private fun release() {
        if (released) return
        released = true
        frames.close()
        player?.closeAsync()
    }

    private companion object {
        fun open(opened: Opened, loop: Boolean): VideoPlayer? {
            // As deep as the server gives. Nobody waits on a press here, and skinema keeps the picture by what was heard.
            val sink = if (opened.audio) {
                AudioOutput.found.open(AudioStream(AudioRole.Video, AudioLatency.Relaxed, opened.file.nameWithoutExtension))
            } else {
                null
            }
            return try {
                VideoPlayer(
                    input = MediaInput.File(opened.file),
                    loop = loop,
                    audio = opened.audio,
                    sink = sink?.forSkinema(),
                    hardware = if (opened.hardware) HwAccel.AUTO else HwAccel.OFF,
                    // A decoration costs nothing in a window nobody sees. What a player drives is a track, and goes on.
                    unwatched = if (opened.linked) WhenUnwatched.KeepTime else WhenUnwatched.Freeze,
                )
            } catch (e: Exception) {
                sink?.close()
                log.error("The wallpaper {} does not open", opened.file, e)
                null
            } catch (e: LinkageError) {
                sink?.close()
                log.error("The wallpaper {} has nothing to play it", opened.file, e)
                null
            }
        }
    }
}

/** Where the clip got to, kept over a player made anew for a setting it cannot be told. By the file, so another starts at its start. */
private class Reached {
    @Volatile
    var nanos: Long = 0L
}

/**
 * [scene]'s file as a clip that plays. Null until the first frame, and where it fails.
 *
 * The frames are taken off the thread that draws, one at a time: the next after the window has drawn the one before. So the
 * window is drawn as often as the clip has a frame and not as often as the screen refreshes, and a window that does not draw
 * takes none, by which the player knows that nobody looks.
 */
@Composable
internal fun rememberClipPainter(scene: WallpaperScene): Painter? {
    val settings = scene.settings
    val linked = settings.audio && settings.linkToPlayers
    val loop = settings.loopMode != BackgroundLoopMode.PlayOnce
    val opened = Opened(scene.file, settings.audio, linked, settings.hardwareDecode)
    val reached = remember(scene.file) { Reached() }
    val clip = remember(opened) { Clip(opened, loop, settings.animationSpeedMultiplier) }
    val player = clip.player ?: return null

    LaunchedEffect(player, settings.animationSpeedMultiplier) { player.setRate(settings.animationSpeedMultiplier) }
    LaunchedEffect(player, loop) { player.loop = loop }
    // Kept by the file, so a player made anew for a setting shows it at once.
    val picture = remember(scene.file) { MutableStateFlow<Picture?>(null) }
    if (settings.audio) ClipSound(scene, player, linked, picture)

    var stamp by remember(clip) { mutableIntStateOf(0) }
    var size by remember(clip) { mutableStateOf<Size?>(null) }
    val pictured by rememberUpdatedState(scene.pictured)
    var resumed by remember(clip) { mutableStateOf(false) }

    LaunchedEffect(clip, scene.seen) {
        if (!scene.seen) {
            player.reportVisible(false)
            return@LaunchedEffect
        }
        // Withdrawn, and the first take below is what tells the player it is watched again.
        player.reportVisible(null)
        var asked = 0L
        while (isActive) {
            val change = player.changeCount
            if (!resumed && player.state != VideoPlayer.State.Opening) {
                resumed = true
                // Roughly there is enough for a wallpaper.
                if (reached.nanos > 0L) player.seek(reached.nanos, exact = false)
            }
            if (withContext(pumps) { clip.take() }) {
                if (size == null) {
                    withContext(pumps) { clip.pixels()?.also { pictured(it.rgba, it.width, it.height) } }?.let { size = shown(it, player.rotationDegrees) }
                }
                stamp++
                val now = withFrameNanos { it }
                if (now - asked >= POSITION_ASKED_NANOS) {
                    asked = now
                    withContext(pumps) { player.positionNanos() }.takeIf { it > 0L }?.let { reached.nanos = it }
                    if (linked && picture.value == null) {
                        picture.value = withContext(pumps) { clip.pixels()?.let { pictureOf(Raster(it.width, it.height, it.rgba), player.rotationDegrees) } }
                    }
                }
                continue
            }
            if (player.state is VideoPlayer.State.Failed || player.state == VideoPlayer.State.Closed) break
            // Drawn and nothing new behind it. A take is worth making again only once something has changed.
            do {
                val now = runInterruptible(pumps) { player.awaitChange(change, WAIT_NANOS) }
            } while (now == change)
        }
    }

    val state = rememberPlayerState(player)
    if (state is VideoPlayer.State.Failed) {
        LaunchedEffect(player) { log.error("The wallpaper {} failed to play", scene.file, state.cause) }
        return null
    }
    val shown = size ?: return null
    return remember(clip, shown) { ClipPainter(clip.frames, shown, player.rotationDegrees) { stamp } }
}

/** The sound of [player], at the volume of the settings, and the clip on the channel while it is [linked]. */
@Composable
private fun ClipSound(scene: WallpaperScene, player: VideoPlayer, linked: Boolean, picture: StateFlow<Picture?>) {
    val level = scene.settings.audioVolume
    val keepVolume by rememberUpdatedState(scene.keepVolume)
    // The volume goes through the clip, since another player can have the channel and then this one is quiet whatever is set.
    val clip = remember(player) {
        WallpaperClip(scene.file, { player.asPlayback(scene.file) }, player::setVolume, { keepVolume(it) }, level, picture)
    }
    LaunchedEffect(clip, level) { clip.setLevel(level) }
    if (linked) {
        // The channel is made when it is first read, and a linked wallpaper is on it with no player on screen.
        val _ = rememberScopedSource(PlayerKeys.Now)
        DisposableEffect(clip) {
            val link = clip.link()
            onDispose { link.close() }
        }
    }
}

/** The size as it is seen: a quarter turn swaps the sides. */
private fun shown(pixels: RgbaPixels, turn: Int): Size =
    if (turn % 180 == 0) Size(pixels.width.toFloat(), pixels.height.toFloat()) else Size(pixels.height.toFloat(), pixels.width.toFloat())

/** Draws the clip's current frame, once per draw: the frame before it is given back then. [stamp] is read as it draws, so a frame asks for a draw and no composition. */
private class ClipPainter(
    private val frames: VideoFrameHolder,
    override val intrinsicSize: Size,
    private val turn: Int,
    private val stamp: () -> Int,
) : Painter() {
    override fun DrawScope.onDraw() {
        val _ = stamp()
        val frame = frames.frameForDraw() ?: return
        // The frame lies as it was stored, inside a turned scope.
        val stored = if (turn % 180 == 0) size else Size(size.height, size.width)
        val rect = Rect(Offset(center.x - stored.width / 2f, center.y - stored.height / 2f), stored)
        rotate(turn.toFloat()) { with(frame) { drawInto(rect) } }
    }
}
