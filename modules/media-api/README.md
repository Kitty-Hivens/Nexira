# media-api

Showing a video: over the window, or in place on a page.

## Use

```kotlin
val show = rememberScopedCommand(MediaKeys.ShowVideo)
show?.invoke(VideoShow(url))                              // over the window, with controls

val player = LocalWidgetRegistry.current[MediaWidgets.Video]
player?.Render(videoWidget("my.video", VideoEmbed(url)))  // in place, as large as its box
```

A page with several videos tells them, and the player leads from one to the next. Take them away as the page goes:

```kotlin
val tell = rememberScopedCommand(MediaKeys.SetPlaylist)
DisposableEffect(videos) {
    tell?.invoke(videos.map { VideoShow(it.url, it.still, title = it.title) })
    onDispose { tell?.invoke(emptyList()) }
}
```

`isPlayableVideoUrl(url)` tells whether an address is a video at all.

## Things to know

- **Without a media module** the command has no answer and the widget is not there. Show your still picture then.
- **With `controls`** the player in place has its own way to the full screen and back. Without them it is a banner: no wait is shown, and until it plays there is the poster or whatever lies under it.
- **`title` and `by` may be left out.** The page of the video, the tags in its file and its address are asked in turn.
- **The same address is the same video** wherever it is shown with controls.
