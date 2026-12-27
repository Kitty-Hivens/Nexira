# skinema-playback

Плеер skinema в виде `Playback` из `playback-api`:

```kotlin
videoPlayback(source, want) { input, wanted -> openSkinema(input, stream, paused = wanted.paused) }
soundPlayback(source, want) { input, wanted -> VideoPlayer(input, audio = true, startPaused = wanted.paused) }
player.asPlayback(file)   // плеер, который вы открыли и рисуете сами
```

Из первого сделан `video-skinema`, из второго `playback-skinema`. Третий управляет плеером, который остаётся вашим: закрытие `Playback` его не закрывает.

Блок выполняется в другом потоке: он просит поток у звукового сервера, а это может занять секунды. `Playback` возвращается сразу, и всё, что ему сказали до появления плеера, применяется к плееру, когда тот готов. Плеер, который появился после закрытия `Playback`, сразу закрывается. Остальное, что создаёт блок, в этом случае закрываете вы.
