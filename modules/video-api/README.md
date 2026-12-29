# video-api

A playback with a picture.

## Use

```kotlin
val video = VideoEngine.found?.open(PlaybackSource.File(path), PlaybackWant(paused = true)) ?: return
video.playback.play()

video.Picture(Modifier.fillMaxSize(), fill = false)   // in a composition
video.close()
```

`video.playback` is a `Playback` of `playback-api`, so it is paused, moved and followed like any other. `VideoEngine.stills` looks into a file beside whatever plays it, for the picture over a timeline.

## Things to know

- **Close the video**, not its playback.
- **`Picture` draws nothing** until there is a frame and where the file fails, so what lies under it shows.
- **Draw it in one place at a time.** Going from one place to another moves nothing: it is the same video.
- **While nobody draws it**, a video that can be heard goes on and a silent one stands.
- **`glance` is for colours**: a small copy of the frame on screen.
- **`open(quick = true)`** draws the quicker way an engine has and does not vouch for on every graphics card. `VideoKeys.Quick` is what the person chose, absent where nothing offers the choice, and `Video.quick` says how the frame on screen was drawn.
