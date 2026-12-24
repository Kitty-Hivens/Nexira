package dev.hivens.nexira

import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dev.hivens.player.api.NowPlaying
import dev.hivens.player.api.PlayerAbility
import dev.hivens.player.api.PlayerCommand
import dev.hivens.player.api.PlayerKeys
import dev.hivens.player.api.PlayerStatus
import dev.hivens.player.api.RepeatMode
import dev.hivens.scope.LevelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * The launcher's channel as the system's media session sees a player: what plays, from [now], and what the notification and
 * the lock screen are pressed for, to [run].
 */
@OptIn(UnstableApi::class) // SimpleBasePlayer, which Media3 still marks unstable
class ChannelSession(
    private val now: StateFlow<NowPlaying>,
    private val run: (PlayerCommand) -> Unit,
    scope: CoroutineScope,
) : SimpleBasePlayer(Looper.getMainLooper()) {

    private val watching = scope.launch(Dispatchers.Main) { now.collect { invalidateState() } }

    override fun getState(): State {
        val playing = now.value
        val duration = playing.durationMs
        val items = playing.queue.mapIndexed { i, entry ->
            val current = i == playing.index
            val track = if (current) playing.track ?: entry else entry
            val metadata = MediaMetadata.Builder().setTitle(track.title).apply {
                track.artist?.let { setArtist(it) }
                track.album?.let { setAlbumTitle(it) }
                track.picture?.let { setArtworkData(it.bytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER) }
            }.build()
            MediaItemData.Builder(entry.id)
                .setMediaItem(MediaItem.Builder().setMediaId(entry.id).setMediaMetadata(metadata).build())
                .setDurationUs(if (current && duration != null) duration * 1_000L else C.TIME_UNSET)
                .setIsSeekable(PlayerAbility.Seek in playing.can)
                .build()
        }
        val runs = playing.playhead.running
        return State.Builder()
            .setAvailableCommands(COMMANDS)
            .setPlaylist(items)
            .setCurrentMediaItemIndex(playing.index.coerceAtLeast(0))
            .setPlaybackState(if (playing.status == PlayerStatus.Empty || playing.status == PlayerStatus.Failed) STATE_IDLE else STATE_READY)
            .setPlayWhenReady(playing.status == PlayerStatus.Playing, PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
            .setContentPositionMs(
                playing.playhead.at(System.nanoTime()).let { at -> if (runs) PositionSupplier.getExtrapolating(at, playing.playhead.rate) else PositionSupplier.getConstant(at) },
            )
            .setRepeatMode(
                when (playing.repeat) {
                    RepeatMode.Off -> REPEAT_MODE_OFF
                    RepeatMode.One -> REPEAT_MODE_ONE
                    RepeatMode.Queue -> REPEAT_MODE_ALL
                },
            )
            .build()
    }

    override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> = does(if (playWhenReady) PlayerCommand.Play else PlayerCommand.Pause)

    override fun handleStop(): ListenableFuture<*> = does(PlayerCommand.Stop)

    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> = does(
        when (seekCommand) {
            COMMAND_SEEK_TO_NEXT, COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> PlayerCommand.Next
            COMMAND_SEEK_TO_PREVIOUS, COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> PlayerCommand.Previous
            else ->
                if (mediaItemIndex != now.value.index) PlayerCommand.PlayAt(mediaItemIndex)
                else PlayerCommand.SeekTo(if (positionMs == C.TIME_UNSET) 0L else positionMs)
        },
    )

    override fun handleSetRepeatMode(repeatMode: Int): ListenableFuture<*> = does(
        PlayerCommand.SetRepeat(
            when (repeatMode) {
                REPEAT_MODE_ONE -> RepeatMode.One
                REPEAT_MODE_ALL -> RepeatMode.Queue
                else -> RepeatMode.Off
            },
        ),
    )

    override fun handleRelease(): ListenableFuture<*> {
        watching.cancel()
        return Futures.immediateVoidFuture()
    }

    private fun does(command: PlayerCommand): ListenableFuture<*> {
        run(command)
        return Futures.immediateVoidFuture()
    }

    private companion object {
        val COMMANDS: Player.Commands = Player.Commands.Builder()
            .addAll(
                COMMAND_PLAY_PAUSE,
                COMMAND_STOP,
                COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
                COMMAND_SEEK_TO_NEXT,
                COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                COMMAND_SEEK_TO_PREVIOUS,
                COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                COMMAND_SEEK_TO_MEDIA_ITEM,
                COMMAND_SET_REPEAT_MODE,
                COMMAND_GET_CURRENT_MEDIA_ITEM,
                COMMAND_GET_TIMELINE,
                COMMAND_GET_METADATA,
            )
            .build()
    }
}

/** The launcher's channel, as the application holds it: what plays, and what drives it. */
class LauncherChannel(val now: StateFlow<NowPlaying>, val run: (PlayerCommand) -> Unit)

/** The channel of the launcher's own process, or null in a build without a player. */
fun NexiraApp.channel(): LauncherChannel? {
    val app = graph.get<LevelScope>()
    val now = app.find(PlayerKeys.Now)?.state ?: return null
    val run = app.findCommand(PlayerKeys.Do) ?: return null
    return LauncherChannel(now) { run.run(it) }
}
