# audio-skinema

A skinema player heard on a stream of `audio-api`:

```kotlin
val player = openSkinema(MediaInput.File(path), AudioStream(AudioRole.Video, name = "Video"))
```

It throws where skinema does not load, a `LinkageError`, and where the person turned it off in recovery (`SkinemaGate`). A file it cannot read is a player that fails.

`AudioSink.forSkinema()` is the stream alone as the sink such a player takes, which closes it.
