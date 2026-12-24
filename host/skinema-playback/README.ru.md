# skinema-playback

Плеер skinema в виде `Playback` из `playback-api`:

```kotlin
soundPlayback(source, want) { input, wanted -> VideoPlayer(input, audio = true, startPaused = wanted.paused) }
player.asPlayback(file)   // плеер, который вы открыли и рисуете сами
```

Из первого сделан движок `playback-skinema`. Второй управляет плеером, который остаётся вашим: закрытие `Playback` его не закрывает.
