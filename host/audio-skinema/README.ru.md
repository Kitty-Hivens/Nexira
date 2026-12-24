# audio-skinema

Поток `audio-api` в виде приёмника, который берёт плеер skinema:

```kotlin
VideoPlayer(input = input, audio = true, sink = AudioOutput.found.open(stream)?.forSkinema())
```

Плеер сам закрывает переданный приёмник. Если плеер не создался, закройте приёмник сами.

`SkinemaGate.enabled` равен false, если skinema отключили в режиме восстановления. Проверяйте его, прежде чем открывать плеер.
