# audio-skinema

Плеер skinema, который слышно через поток `audio-api`:

```kotlin
val player = openSkinema(MediaInput.File(path), AudioStream(AudioRole.Video, name = "Video"))
```

Бросает исключение, если skinema не загрузилась (это `LinkageError`) или её отключили в режиме восстановления (`SkinemaGate`). Файл, который она не читает, это плеер в состоянии ошибки.

`AudioSink.forSkinema()` это один только поток в виде приёмника для такого плеера, который его и закроет.
