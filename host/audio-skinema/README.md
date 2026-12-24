# audio-skinema

A stream of `audio-api` as the sink a skinema player takes:

```kotlin
VideoPlayer(input = input, audio = true, sink = AudioOutput.found.open(stream)?.forSkinema())
```

The player closes the sink it was given. If the player fails to construct, close it yourself.

`SkinemaGate.enabled` is false where the person turned skinema off in recovery. Ask it before you open a player.
