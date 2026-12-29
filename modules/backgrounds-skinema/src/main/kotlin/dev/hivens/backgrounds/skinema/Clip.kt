package dev.hivens.backgrounds.skinema

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.painter.Painter
import dev.hivens.audio.api.AudioLatency
import dev.hivens.audio.api.AudioRole
import dev.hivens.audio.api.AudioStream
import dev.hivens.audio.skinema.openSkinema
import dev.hivens.background.api.BackgroundLoopMode
import dev.hivens.background.api.WallpaperScene
import dev.hivens.playback.api.Picture
import dev.hivens.player.api.PlayerKeys
import dev.hivens.raster.api.Raster
import dev.hivens.scope.rememberScopedSource
import dev.hivens.skinema.compose.rememberPlayerState
import dev.hivens.skinema.libav.HwAccel
import dev.hivens.skinema.libav.MediaInput
import dev.hivens.skinema.picture.PlayerPicture
import dev.hivens.skinema.playback.asPlayback
import dev.hivens.skinema.player.VideoPlayer
import dev.hivens.skinema.player.WhenUnwatched
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.nio.file.Path
import kotlin.io.path.nameWithoutExtension

private val log = LoggerFactory.getLogger(Clip::class.java)

/** How often it is asked where the clip got to. The question goes to the sound server, and the answer is needed roughly. */
private const val POSITION_ASKED_NANOS = 1_000_000_000L

/** What a player cannot be told once it is made. Another of these is another player. */
private data class Opened(val file: Path, val audio: Boolean, val linked: Boolean, val hardware: Boolean)

/**
 * A player over one wallpaper and its picture.
 *
 * A [RememberObserver], since the player starts as it is made, during composition: one abandoned before it applies never runs
 * its effects, and nothing else would close it.
 */
private class Clip(opened: Opened, loop: Boolean, speed: Float) : RememberObserver {
    /** Null where the natives do not load or the file does not open. */
    val picture: PlayerPicture? = open(opened, loop)?.also { it.setRate(speed) }?.let { PlayerPicture(it) }

    override fun onRemembered() = Unit
    override fun onForgotten() = release()
    override fun onAbandoned() = release()

    private fun release() {
        picture?.close()
        picture?.player?.closeAsync()
    }

    private companion object {
        fun open(opened: Opened, loop: Boolean): VideoPlayer? = try {
            openSkinema(
                MediaInput.File(opened.file),
                // As deep as the server gives. Nobody waits on a press here, and skinema keeps the picture by what was heard.
                sound = if (opened.audio) AudioStream(AudioRole.Video, AudioLatency.Relaxed, opened.file.nameWithoutExtension) else null,
                loop = loop,
                hardware = if (opened.hardware) HwAccel.AUTO else HwAccel.OFF,
                // A decoration costs nothing in a window nobody sees. What a player drives is a track, and goes on.
                unwatched = if (opened.linked) WhenUnwatched.KeepTime else WhenUnwatched.Freeze,
            )
        } catch (e: Exception) {
            log.error("The wallpaper {} does not open", opened.file, e)
            null
        } catch (e: LinkageError) {
            log.error("The wallpaper {} has nothing to play it", opened.file, e)
            null
        }
    }
}

/** Where the clip got to, kept over a player made anew for a setting it cannot be told. By the file, so another starts at its start. */
private class Reached {
    @Volatile
    var nanos: Long = 0L
}

/** [scene]'s file as a clip that plays. Null until the first frame, and where it fails. */
@Composable
internal fun rememberClipPainter(scene: WallpaperScene): Painter? {
    val settings = scene.settings
    val linked = settings.audio && settings.linkToPlayers
    val loop = settings.loopMode != BackgroundLoopMode.PlayOnce
    val opened = Opened(scene.file, settings.audio, linked, settings.hardwareDecode)
    val reached = remember(scene.file) { Reached() }
    val shown = remember(opened) { Clip(opened, loop, settings.animationSpeedMultiplier) }.picture
    if (shown == null) {
        LaunchedEffect(opened) { scene.failed() }
        return null
    }
    val player = shown.player

    LaunchedEffect(player, settings.animationSpeedMultiplier) { player.setRate(settings.animationSpeedMultiplier) }
    LaunchedEffect(player, loop) { player.loop = loop }
    // Roughly there is enough for a wallpaper.
    LaunchedEffect(player) { if (reached.nanos > 0L) player.seek(reached.nanos, exact = false) }
    // Kept by the file, so a player made anew for a setting shows it at once.
    val cover = remember(scene.file) { MutableStateFlow<Picture?>(null) }
    if (settings.audio) ClipSound(scene, player, linked, loop, cover)

    val pictured by rememberUpdatedState(scene.pictured)
    LaunchedEffect(shown, scene.seen) {
        if (!scene.seen) {
            player.reportVisible(false)
            return@LaunchedEffect
        }
        // Withdrawn, and the first frame taken is what tells the player it is watched again.
        player.reportVisible(null)
        var told = false
        var asked = 0L
        shown.follow { now ->
            if (!told) shown.pixels()?.let { told = true; pictured(it.rgba, it.width, it.height) }
            if (now - asked < POSITION_ASKED_NANOS) return@follow
            asked = now
            withContext(Dispatchers.IO) { player.positionNanos() }.takeIf { it > 0L }?.let { reached.nanos = it }
            if (linked && cover.value == null) {
                cover.value = shown.pixels()?.let { withContext(Dispatchers.IO) { pictureOf(Raster(it.width, it.height, it.rgba), player.rotationDegrees) } }
            }
        }
    }

    val state = rememberPlayerState(player)
    if (state is VideoPlayer.State.Failed) {
        LaunchedEffect(player) {
            log.error("The wallpaper {} failed to play", scene.file, state.cause)
            scene.failed()
        }
        return null
    }
    return shown.painter.takeIf { shown.size != null }
}

/** The sound of [player], at the volume of the settings, and the clip on the channel while it is [linked]. */
@Composable
private fun ClipSound(scene: WallpaperScene, player: VideoPlayer, linked: Boolean, loop: Boolean, picture: StateFlow<Picture?>) {
    val level = scene.settings.audioVolume
    val keepVolume by rememberUpdatedState(scene.keepVolume)
    // The volume goes through the clip, since another player can have the channel and then this one is quiet whatever is set.
    val clip = remember(player) {
        WallpaperClip(scene.file, { player.asPlayback(scene.file) }, player::setVolume, { keepVolume(it) }, level, picture, loop)
    }
    LaunchedEffect(clip, level) { clip.setLevel(level) }
    LaunchedEffect(clip, loop) { clip.setLoops(loop) }
    if (linked) {
        // The channel is made when it is first read, and a linked wallpaper is on it with no player on screen.
        val _ = rememberScopedSource(PlayerKeys.Now)
        val link = remember(scene.file) { WallpaperLink() }
        DisposableEffect(link) { onDispose(link::close) }
        SideEffect { link.show(clip) }
    }
}
