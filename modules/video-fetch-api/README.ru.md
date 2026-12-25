# video-fetch-api

Адрес видео в виде файла на этом компьютере.

## Использование

```kotlin
val fetch = rememberScopedCommand(VideoFetchKeys.Fetch)
val state = rememberScopedSource(VideoFetchKeys.Fetches).valueOrNull()?.get(url)

LaunchedEffect(url) { fetch?.invoke(url) }
when (state) {
    is VideoFetch.Ready -> play(state.file)
    is VideoFetch.Running -> Progress(state.fraction)
    VideoFetch.Elsewhere -> openInBrowser(url)
    ...
}
```

`VideoFetchKeys.About` говорит, что лежит по адресу: название, автор, обложка и доступные качества, 1080 для 1080p. Другое качество просят через `VideoFetchKeys.SetQuality`.

`videoAddress(url)` отличает видео от всего остального по одному адресу.

Чтобы скачивать из места, которого здесь никто не знает, принесите `VideoFetcher`. Его `about` говорит, что лежит по адресу, а `fetch` записывает видео в переданный `VideoTarget`, под его именем и с одним расширением. Оба сообщают о шагах.

## Что нужно знать

- **Адрес скачивается один раз**, сколько бы мест его ни просило, и продолжает скачиваться, когда просивший ушёл. `Stop` останавливает для всех.
- **Просить дёшево.** Готовый файл отвечает сразу, а остановленное или неудачное скачивание начинается снова.
- **Другое качество встаёт на место прежнего**, когда скачается. До этого `Ready.next` говорит, сколько уже есть, а если оно не скачалось, остаётся прежнее.
- **Ошибка это состояние**, `VideoFetch.Failed` с причиной.
- **`Elsewhere` не ошибка.** Просто в этой сборке оттуда никто не скачивает, например страницу видеосервиса на телефоне.
