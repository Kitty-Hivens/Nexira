# video-quick

The choice of the quicker drawing of a video, on a desktop. Put it on the runtime class path of an assembly beside `video-skinema`. It answers `VideoKeys.Quick` and `VideoKeys.SetQuick` of `video-api` and brings the section "Video" to the launcher's settings. The player shows the same choice behind its three dots, and shows none in an assembly without this module.

```kotlin
val quick = rememberScopedSource(VideoKeys.Quick).valueOrNull() == true
val video = VideoEngine.found?.open(source, want, quick = quick)
```

It is off until the person turns it on, and kept in `settings/video.quick.json`. A video that is open keeps what it was opened with, so whoever shows one opens it again where the choice changes.

What it gives and what it risks is the engine's: with skinema the graphics card draws a frame from the planes it was decoded into. A driver that does not build the shader for it leaves the place of the video empty and says nothing.
