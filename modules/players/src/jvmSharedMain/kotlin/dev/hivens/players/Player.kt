package dev.hivens.players

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import dev.hivens.playback.api.Picture
import dev.hivens.playback.api.Playhead
import dev.hivens.player.api.PlayerCommand
import dev.hivens.player.api.PlayerKeys
import dev.hivens.player.api.PlayerStatus
import dev.hivens.player.api.RepeatMode
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.nio.file.Path
import kotlin.time.Duration.Companion.milliseconds

/** What a card draws of the player at one moment, over plain data, so a card renders without a player behind it. */
internal data class Transport(val status: PlayerStatus, val positionMs: Long = 0L, val durationMs: Long = 0L) {
    val idle: Boolean get() = status == PlayerStatus.Empty
    val playing: Boolean get() = status == PlayerStatus.Playing
    val failed: Boolean get() = status == PlayerStatus.Failed

    companion object {
        val Idle = Transport(PlayerStatus.Empty)
    }
}

/** What a card writes of the loaded track. [artwork] is decoded, and null until it is. */
internal data class ShownTrack(val title: String, val artist: String? = null, val album: String? = null, val artwork: ImageBitmap? = null)

/** The channel as a card reads and drives it. */
internal class CardPlayer(
    val state: Transport,
    val track: ShownTrack?,
    val file: Path?,
    val volume: Float,
    val repeat: RepeatMode,
    val queueSize: Int,
    private val run: (PlayerCommand) -> Unit,
) {
    fun playOrPause() = run(PlayerCommand.Toggle)
    fun stop() = run(PlayerCommand.Stop)
    fun skipToNext() = run(PlayerCommand.Next)
    fun skipToPrevious() = run(PlayerCommand.Previous)
    fun seek(positionMs: Long) = run(PlayerCommand.SeekTo(positionMs))
    fun setVolume(level: Float) = run(PlayerCommand.SetVolume(level))
    fun setRepeat(mode: RepeatMode) = run(PlayerCommand.SetRepeat(mode))

    /** Replaces what is on. It plays on if something played, and waits for a press otherwise. */
    fun open(files: List<Path>) = run(PlayerCommand.Open(files))
}

/** What plays now, drawn again as its position moves. Null in a build without a player, where a card draws nothing. */
@Composable
internal fun rememberPlayer(): CardPlayer? {
    val now = rememberScopedSource(PlayerKeys.Now).valueOrNull() ?: return null
    val run = rememberScopedCommand(PlayerKeys.Do) ?: return null
    val position = rememberPosition(now.playhead)
    val artwork = rememberArtwork(now.track?.picture)
    val duration = now.durationMs ?: 0L
    return CardPlayer(
        state = Transport(now.status, if (duration > 0L) position.coerceAtMost(duration) else position, duration),
        track = now.track?.let { ShownTrack(it.title, it.artist, it.album, artwork) },
        file = now.track?.file,
        volume = now.volume,
        repeat = now.repeat,
        queueSize = now.queue.size,
        run = { run(it) },
    )
}

/** Where [playhead] is, read again a few times a second while it runs. */
@Composable
private fun rememberPosition(playhead: Playhead): Long {
    var position by remember(playhead) { mutableLongStateOf(playhead.at(System.nanoTime())) }
    LaunchedEffect(playhead) {
        while (playhead.running) {
            delay(POSITION_REDRAWN)
            position = playhead.at(System.nanoTime())
        }
    }
    return position
}

/** [picture] decoded, or null while it is not and where it does not decode. */
@Composable
private fun rememberArtwork(picture: Picture?): ImageBitmap? {
    val decoded by produceState<ImageBitmap?>(null, picture) {
        value = null
        value = picture?.let { withContext(Dispatchers.Default) { decodeCover(it.bytes) } }
    }
    return decoded
}

private val POSITION_REDRAWN = 200.milliseconds
