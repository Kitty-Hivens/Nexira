package dev.hivens.playback.media3

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import dev.hivens.playback.api.Picture
import dev.hivens.playback.api.Playback
import dev.hivens.playback.api.PlaybackPhase
import dev.hivens.playback.api.PlaybackSource
import dev.hivens.playback.api.PlaybackState
import dev.hivens.playback.api.PlaybackWant
import dev.hivens.playback.api.Playhead
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.slf4j.LoggerFactory
import kotlin.math.abs

/**
 * One playback over an ExoPlayer, which says itself when something changes.
 *
 * It takes the system's audio focus and stops where the headphones go, so a call or another player quiets it. Focus lost for
 * a moment shows as a pause and comes back by itself.
 */
internal class Media3Playback(context: Context, looper: Looper, source: PlaybackSource, want: PlaybackWant) : Playback, Player.Listener {
    private val published = MutableStateFlow(PlaybackState(source))
    override val state: StateFlow<PlaybackState> = published.asStateFlow()
    private val handler = Handler(looper)

    /** The rest is touched on [handler]'s thread alone. */
    private lateinit var player: ExoPlayer
    private var loaded = source
    private var cover: Pair<ByteArray, Picture>? = null
    private var closed = false

    init {
        val _ = handler.post {
            player = open(context, looper)
            player.volume = want.volume
            player.repeatMode = repeatOf(want.loop)
            player.playWhenReady = !want.paused
            player.addListener(this)
            player.setPlaybackSpeed(want.rate.coerceIn(Playback.RATES))
            if (want.startMs > 0L) player.seekTo(want.startMs)
            start(source)
        }
    }

    // setLooper is still marked unstable in Media3, and the player has to run on this thread.
    @OptIn(UnstableApi::class)
    private fun open(context: Context, looper: Looper): ExoPlayer = ExoPlayer.Builder(context)
        .setLooper(looper)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
        .setHandleAudioBecomingNoisy(true)
        .build()

    override fun play() = on {
        if (it.playbackState == Player.STATE_ENDED) it.seekTo(0L)
        it.play()
    }

    override fun pause() = on { if (!it.isCurrentMediaItemLive) it.pause() }

    override fun seek(positionMs: Long) = on {
        if (it.isCurrentMediaItemLive) return@on
        // Its end plays on after a seek, and nobody asked for sound.
        if (it.playbackState == Player.STATE_ENDED) it.pause()
        it.seekTo(positionMs.coerceAtLeast(0L).let { ms -> if (it.duration == C.TIME_UNSET) ms else ms.coerceAtMost(it.duration) })
    }

    override fun setVolume(volume: Float) = on { it.volume = volume.coerceIn(0f, 1f) }

    override fun setLoop(loop: Boolean) = on { it.repeatMode = repeatOf(loop) }

    override fun setRate(rate: Float) = on { it.setPlaybackSpeed(rate.coerceIn(Playback.RATES)) }

    override fun load(source: PlaybackSource) {
        published.update { PlaybackState(source, playhead = Playhead(jump = it.playhead.jump + 1)) }
        on { start(source) }
    }

    override fun close() {
        val _ = handler.post {
            if (closed) return@post
            closed = true
            player.removeListener(this)
            player.release()
        }
    }

    private fun on(call: (ExoPlayer) -> Unit) {
        val _ = handler.post { if (!closed) call(player) }
    }

    private fun start(source: PlaybackSource) {
        loaded = source
        cover = null
        when (source) {
            is PlaybackSource.File -> player.setMediaItem(MediaItem.fromUri(Uri.fromFile(source.path.toFile())))
        }
        player.prepare()
    }

    override fun onEvents(player: Player, events: Player.Events) = show(jumped = false)

    override fun onPositionDiscontinuity(old: Player.PositionInfo, new: Player.PositionInfo, reason: Int) {
        // Another file is counted as it is loaded.
        if (reason == Player.DISCONTINUITY_REASON_SEEK || reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) show(jumped = true)
    }

    override fun onPlayerError(error: PlaybackException) {
        log.warn("Could not play {}", loaded, error)
        show(jumped = false)
    }

    private fun show(jumped: Boolean) {
        val before = published.value
        // Another file was asked for since, and this is still of the one before.
        if (before.source !== loaded) return
        val failure = player.playerError
        val opened = player.playbackState == Player.STATE_READY || player.playbackState == Player.STATE_ENDED
        val phase = when {
            failure != null -> PlaybackPhase.Failed
            player.playbackState == Player.STATE_ENDED -> PlaybackPhase.Ended
            player.playbackState == Player.STATE_READY -> if (player.isPlaying) PlaybackPhase.Playing else PlaybackPhase.Paused
            // Filling its buffer after a seek is no opening.
            else -> before.phase.takeIf { it == PlaybackPhase.Playing || it == PlaybackPhase.Paused } ?: PlaybackPhase.Opening
        }
        val live = player.isCurrentMediaItemLive
        val after = before.copy(
            phase = phase,
            playhead = playhead(before.playhead, jumped),
            durationMs = player.duration.takeIf { it != C.TIME_UNSET && !live } ?: before.durationMs,
            live = live,
            tags = if (opened) tags() else before.tags,
            cover = if (opened) picture() else before.cover,
            failure = failure,
        )
        // [load] says its own from another thread, and what was worked out before it would hide it for good.
        if (!published.compareAndSet(before, after)) show(jumped)
    }

    /** The one before while it still says where the player is, so nothing is published for a clock's few milliseconds. */
    private fun playhead(before: Playhead, jumped: Boolean): Playhead {
        val now = System.nanoTime()
        val running = player.isPlaying
        val position = player.currentPosition
        val rate = player.playbackParameters.speed
        if (!jumped && running == before.running && rate == before.rate && abs(before.at(now) - position) < DRIFT_MS) return before
        return Playhead(position, now, running, rate, jump = if (jumped) before.jump + 1 else before.jump)
    }

    private fun tags(): Map<String, String> {
        val said = player.mediaMetadata
        return buildMap {
            said.title?.let { put("title", it.toString()) }
            said.artist?.let { put("artist", it.toString()) }
            said.albumArtist?.let { put("album_artist", it.toString()) }
            said.albumTitle?.let { put("album", it.toString()) }
        }
    }

    private fun picture(): Picture? {
        val bytes = player.mediaMetadata.artworkData ?: return null
        cover?.let { (known, picture) -> if (known === bytes) return picture }
        return Picture(bytes).also { cover = bytes to it }
    }

    private companion object {
        val log = LoggerFactory.getLogger(Media3Playback::class.java)
        const val DRIFT_MS = 40L
        fun repeatOf(loop: Boolean) = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }
}
