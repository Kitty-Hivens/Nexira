# skinema-playback

A skinema player as a `Playback` of `playback-api`:

```kotlin
videoPlayback(source, want) { input, wanted -> openSkinema(input, stream, paused = wanted.paused) }
soundPlayback(source, want) { input, wanted -> VideoPlayer(input, audio = true, startPaused = wanted.paused) }
player.asPlayback(file)   // a player you opened and draw yourself
```

`video-skinema` is made of the first and `playback-skinema` of the second. The third drives a player that stays yours: closing the playback leaves it open.

The block runs on another thread, since it asks the sound server for a stream and that can take seconds. The playback is there at once, and what it is told meanwhile is done to the player as it comes. A player that comes after the playback was closed is closed at once. What else the block makes is yours to close then.
