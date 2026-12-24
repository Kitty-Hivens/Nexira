package dev.hivens.playback.skinema

import dev.hivens.playback.api.Playback
import dev.hivens.playback.api.PlaybackEngine
import dev.hivens.playback.api.PlaybackSource
import dev.hivens.playback.api.PlaybackWant
import dev.hivens.skinema.player.VideoPlayer
import kotlinx.coroutines.Dispatchers
import java.nio.file.Path

/** Found by the playback API through its service registration, so nothing names it. */
class SkinemaEngine : PlaybackEngine {
    override fun open(source: PlaybackSource, want: PlaybackWant): Playback =
        SkinemaPlayback(source, want, ::skinemaDeck, Dispatchers.IO, System::nanoTime)
}

/**
 * A [Playback] of a player another part opened on [file] and draws, a wallpaper's. It moves and pauses that player, and
 * closing it leaves the player as it is. Not for a player with sound alone, and never [Playback.load] it.
 */
fun VideoPlayer.asPlayback(file: Path): Playback = SkinemaPlayback(
    PlaybackSource.File(file),
    PlaybackWant(loop = loop),
    { _, _ -> PlayerDeck(this, revives = true, onClose = {}) },
    Dispatchers.IO,
    System::nanoTime,
)
