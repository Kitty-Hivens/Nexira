# skinema-playback

A skinema player as a `Playback` of `playback-api`:

```kotlin
videoPlayback(source, want) { input, wanted -> openSkinema(input, stream, paused = wanted.paused) }
soundPlayback(source, want) { input, wanted -> VideoPlayer(input, audio = true, startPaused = wanted.paused) }
player.asPlayback(file)   // a player you opened and draw yourself
```

`video-skinema` is made of the first and `playback-skinema` of the second. The third drives a player that stays yours: closing the playback leaves it open.
