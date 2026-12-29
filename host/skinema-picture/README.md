# skinema-picture

The picture of a skinema player as something Compose draws, for a wallpaper and for a video:

```kotlin
val picture = remember(player) { PlayerPicture(player) }
LaunchedEffect(picture) { picture.follow() }
Image(picture.painter, contentDescription = null)
```

One to a player, since the player hands each frame to one reader. `size` is null until the first frame. Close it with the player: it does not close the player itself. It can be made on any thread.

`PlayerPicture(player, planes = true)` draws from the planes a frame was decoded into, through a shader. A driver that does not build it draws nothing and says nothing, so leave the person a switch. `fromPlanes` says whether the frame on screen came that way.
