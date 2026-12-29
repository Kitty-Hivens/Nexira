# sound-api

A clip of samples, and where it is played.

## Use

```kotlin
val out = rememberSoundOut()
Button(onClick = { out().play(clip, gain = 0.5f) })
```

For a press, a step or a notice use the sound axis of the look instead, `rememberSounds()` of `look/sound-api`, so the sound is the look's and not yours.

## Things to know

- **Ask `out()` each time.** It is `SoundOut.Silent` while nothing is heard, so there is nothing to make a clip for.
- **A sound that cannot be played now is dropped**, never queued.
- **A loop glides** to the gain and the pan it is given, and has to be closed.
- **Music and video do not go through here.** A decoder takes a stream of `audio-api`.
