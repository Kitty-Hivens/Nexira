# playback-api

Playing one file: started, paused, moved, and where it is. A player with a queue and controls is built on it, see `player-api`.

## Use

```kotlin
val playback = PlaybackEngine.found?.open(PlaybackSource.File(path), PlaybackWant(paused = true)) ?: return
playback.play()
val position = playback.state.value.playhead.at(System.nanoTime())
```

## Things to know

- **`state` does not change as time passes.** Work the position out with `playhead.at`, and redraw at your own rate.
- **`playhead.jump` grows** when the position moved other than by playing: a seek, a lap, another source.
- **`setRate` keeps the pitch.** A position worked out with `playhead.at` goes at that speed too.
- **`load` keeps the volume, the loop and the speed.** The sound is opened again for each file, so there is a short gap between two.
- **A failure is a state**, `PlaybackPhase.Failed` with its cause, and never a throw. `load` another source to go on.
- **A live source** is neither paused nor moved.
