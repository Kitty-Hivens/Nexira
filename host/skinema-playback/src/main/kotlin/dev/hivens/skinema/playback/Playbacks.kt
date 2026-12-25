package dev.hivens.skinema.playback

import dev.hivens.playback.api.Playback
import dev.hivens.playback.api.PlaybackSource
import dev.hivens.playback.api.PlaybackWant
import dev.hivens.skinema.libav.MediaInput
import dev.hivens.skinema.player.VideoPlayer
import kotlinx.coroutines.Dispatchers
import java.nio.file.Path

/**
 * A [Playback] of sound alone over the players [open] makes. One player is kept from a source to the next where it takes
 * both, and another is opened where it does not.
 */
fun soundPlayback(source: PlaybackSource, want: PlaybackWant, open: (MediaInput, PlaybackWant) -> VideoPlayer): Playback = SkinemaPlayback(
    source,
    want,
    { next, wanted -> open(next.input(), wanted).let { PlayerDeck(it, revives = false, onClose = it::closeAsync) } },
    Dispatchers.IO,
    System::nanoTime,
)

/** A [Playback] of a picture and its sound over the players [open] makes, which are closed with it. */
fun videoPlayback(source: PlaybackSource, want: PlaybackWant, open: (MediaInput, PlaybackWant) -> VideoPlayer): Playback = SkinemaPlayback(
    source,
    want,
    { next, wanted -> open(next.input(), wanted).let { PlayerDeck(it, revives = true, onClose = it::closeAsync) } },
    Dispatchers.IO,
    System::nanoTime,
)

/**
 * A [Playback] of a player another part opened on [file] and draws, a wallpaper's. It moves and pauses that player, and
 * closing it leaves the player as it is. Not for a player with sound alone, and never [Playback.load] it.
 */
fun VideoPlayer.asPlayback(file: Path): Playback = SkinemaPlayback(
    PlaybackSource.File(file),
    PlaybackWant(loop = loop, rate = rate),
    { _, _ -> PlayerDeck(this, revives = true, onClose = {}) },
    Dispatchers.IO,
    System::nanoTime,
)
