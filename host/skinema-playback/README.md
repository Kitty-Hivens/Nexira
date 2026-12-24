# skinema-playback

A skinema player as a `Playback` of `playback-api`:

```kotlin
soundPlayback(source, want) { input, wanted -> VideoPlayer(input, audio = true, startPaused = wanted.paused) }
player.asPlayback(file)   // a player you opened and draw yourself
```

`playback-skinema` is the engine made of the first. The second drives a player that stays yours: closing the playback leaves it open.
