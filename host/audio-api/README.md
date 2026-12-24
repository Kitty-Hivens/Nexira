# audio-api

Where sound leaves the launcher: one stream per thing that plays, on one connection to the sound server.

## Use

```kotlin
val sink = AudioOutput.found.open(AudioStream(AudioRole.Interface, AudioLatency.Low, name)) ?: return
val format = AudioFormat(sampleRate = 48_000, channels = 2, encoding = PcmEncoding.F32LE)
if (sink.accepts(format)) sink.open(format)
```

A skinema player takes the same sink as `sink.forSkinema()`, from `audio-skinema`.

## Things to know

- **Null is a normal answer**: no device, no provider in the build, a refused stream. A decoder then opens its own line.
- **`write` blocks until the device has taken the bytes**, which paces the thread that writes.
- **Ask before relying on it.** `accepts` answers for a format, `capabilities` for what the backend can do.
- **A latency is a request.** `latencyNanos` says what was granted.
- **The role is policy.** The desktop routes, pauses and ducks by it, so a video never calls itself music.
- **`onLost` says an output that was sounding is gone**, headphones above all. The stream itself goes on through what is left.
- **Short clips go through `sound-api`**, which mixes them into one stream.
