# skinema-playback

Плеер skinema в виде `Playback` из `playback-api`:

```kotlin
videoPlayback(source, want) { input, wanted -> openSkinema(input, stream, paused = wanted.paused) }
soundPlayback(source, want) { input, wanted -> VideoPlayer(input, audio = true, startPaused = wanted.paused) }
player.asPlayback(file)   // плеер, который вы открыли и рисуете сами
```

Из первого сделан `video-skinema`, из второго `playback-skinema`. Третий управляет плеером, который остаётся вашим: закрытие `Playback` его не закрывает.
