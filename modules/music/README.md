# music

The person's files, played one after another: the queue, how it repeats and how loud it is. A player of `player-api`, driven through `PlayerKeys`.

## Use

Add `nexira.music` to the build, beside `player` and a provider of `playback-api`.

```kotlin
val run = rememberScopedCommand(PlayerKeys.Do)

run?.invoke(PlayerCommand.Open(files))
run?.invoke(PlayerCommand.Play)
```

## Things to know

- **`Open` replaces the queue and `Enqueue` adds to it.** Neither starts what was not playing.
- **A file is open only while there is something to hear or to move.** A queue from the last start is shown by its file names until it is played, and its end gives the sound stream back.
- **A file that cannot be played is shown as failed**, not skipped. Playing it again tries it again.
- **A video that carries no cover shows a frame of itself**, once it is open. That takes a provider of `video-api` and one of `raster-api`.
- **The settings are `settings/music.json`.** A launcher from before the module finds the volume and the queue where it kept them.
