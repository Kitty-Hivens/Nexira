# media-api

Показ видео: поверх окна или на месте в странице.

## Использование

```kotlin
val show = rememberScopedCommand(MediaKeys.ShowVideo)
show?.invoke(VideoShow(url))                              // поверх окна, с управлением

val player = LocalWidgetRegistry.current[MediaWidgets.Video]
player?.Render(videoWidget("my.video", VideoEmbed(url)))  // на месте, во всю свою рамку
```

Если видео на странице несколько, перечислите их, и плеер сможет переходить от одного к другому. Когда страница уходит, уберите их:

```kotlin
val tell = rememberScopedCommand(MediaKeys.SetPlaylist)
DisposableEffect(videos) {
    tell?.invoke(videos.map { VideoShow(it.url, it.still, title = it.title) })
    onDispose { tell?.invoke(emptyList()) }
}
```

`isPlayableVideoUrl(url)` говорит, видео ли вообще по этому адресу.

## Что нужно знать

- **Без модуля медиа** на команду никто не отвечает, а виджета нет. Покажите тогда неподвижную картинку.
- **С `controls`** плеер на месте сам умеет уходить на полный экран и обратно. Без них это баннер: ожидание не показывается, а до начала видно заставку или то, что лежит под ним.
- **`title` и `by` можно не указывать.** Тогда по очереди спрашиваются страница видео, теги в файле и сам адрес.
- **Один адрес это одно видео**, где бы его ни показывали с управлением.
