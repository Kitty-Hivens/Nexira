package dev.hivens.playback.skinema

import dev.hivens.audio.api.AudioLatency
import dev.hivens.audio.api.AudioOutput
import dev.hivens.audio.api.AudioRole
import dev.hivens.audio.api.AudioStream
import dev.hivens.audio.skinema.SkinemaGate
import dev.hivens.audio.skinema.forSkinema
import dev.hivens.playback.api.PlaybackSource
import dev.hivens.playback.api.PlaybackWant
import dev.hivens.skinema.libav.MediaInput
import dev.hivens.skinema.player.VideoPlayer
import kotlinx.coroutines.runInterruptible

/** What [SkinemaPlayback] uses of skinema's player, so its own part is tested without FFmpeg and a sound server. */
internal interface Deck : AutoCloseable {
    val state: VideoPlayer.State
    val source: PlaybackSource

    /** Why the last [setSource] was refused. A new object for every refusal. */
    val sourceFailure: Throwable?
    val durationNanos: Long?
    val seekable: Boolean

    /** Whether no sound is being played: what is loaded has none that decodes, or there is no device. */
    val silent: Boolean
    val tags: Map<String, String>
    val coverArt: ByteArray?
    val changeCount: Long
    fun positionNanos(): Long
    fun resume()
    fun pause()
    fun seek(nanos: Long)
    fun setVolume(volume: Float)
    fun setLoop(loop: Boolean)
    fun setSource(source: PlaybackSource)

    /**
     * Whether a seek starts it again from its end. It does not where there is sound alone, and those go to their end
     * again at once.
     */
    val revives: Boolean

    /** Waits until [changeCount] is no longer [since], for [timeoutNanos] at most. */
    suspend fun awaitChange(since: Long, timeoutNanos: Long)
}

/** Opens a [Deck], or throws where the decoder does not load. */
internal fun interface Decks {
    fun open(source: PlaybackSource, want: PlaybackWant): Deck
}

/** Skinema's player on a stream of the launcher's own output, as deep as the server gives: nothing here waits on a press. */
internal fun skinemaDeck(source: PlaybackSource, want: PlaybackWant): Deck {
    check(SkinemaGate.enabled) { "skinema is switched off" }
    val sink = AudioOutput.found.open(AudioStream(AudioRole.Music, AudioLatency.Relaxed, want.name))
    val player = try {
        VideoPlayer(
            input = source.input(),
            loop = want.loop,
            audio = true,
            sink = sink?.forSkinema(),
            startPaused = want.paused,
            volume = want.volume,
        )
    } catch (e: Throwable) {
        // The player closes the sink it was given, and there is no player.
        sink?.close()
        throw e
    }
    return PlayerDeck(player, revives = false, onClose = player::closeAsync)
}

private fun PlaybackSource.input(): MediaInput = when (this) {
    is PlaybackSource.File -> MediaInput.File(path)
}

internal class PlayerDeck(private val player: VideoPlayer, override val revives: Boolean, private val onClose: () -> Unit) : Deck {
    override val state get() = player.state
    override val source: PlaybackSource
        get() = when (val input = player.source) {
            is MediaInput.File -> PlaybackSource.File(input.path)
            is MediaInput.Stream -> error("no stream is opened here")
        }
    override val sourceFailure get() = player.sourceFailure
    override val durationNanos get() = player.durationNanos
    override val seekable get() = player.seekable
    override val silent get() = player.activeAudioFormat == null
    override val tags get() = player.tags
    override val coverArt get() = player.coverArt
    override val changeCount get() = player.changeCount
    override fun positionNanos() = player.positionNanos()
    override fun resume() = player.resume()
    override fun pause() = player.pause()
    override fun seek(nanos: Long) = player.seek(nanos)
    override fun setVolume(volume: Float) = player.setVolume(volume)
    override fun setLoop(loop: Boolean) {
        player.loop = loop
    }

    override fun setSource(source: PlaybackSource) = player.setSource(source.input())
    override suspend fun awaitChange(since: Long, timeoutNanos: Long) = runInterruptible {
        val _ = player.awaitChange(since, timeoutNanos)
    }

    override fun close() = onClose()
}
