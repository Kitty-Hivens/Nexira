# media-api

Showing a video: over the window, or in place on a page.

## Use

```kotlin
val show = rememberScopedCommand(MediaKeys.ShowVideo)
show?.invoke(VideoShow(url))                              // over the window, with controls

val player = LocalWidgetRegistry.current[MediaWidgets.Video]
player?.Render(videoWidget("my.video", VideoEmbed(url)))  // in place, as large as its box
```

`isPlayableVideoUrl(url)` tells whether an address is a video at all.

## Things to know

- **Without a media module** the command has no answer and the widget is not there. Show your still picture then.
- **With `controls`** the player in place has its own way to the full screen and back. Without them it is a banner: no wait is shown, and until it plays there is the poster or whatever lies under it.
- **The same address is the same video** wherever it is shown with controls.
