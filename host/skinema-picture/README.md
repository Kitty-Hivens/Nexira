# skinema-picture

The picture of a skinema player as something Compose draws, for a wallpaper and for a video:

```kotlin
val picture = remember(player) { PlayerPicture(player) }
LaunchedEffect(picture) { picture.follow() }
Image(picture.painter, contentDescription = null)
```

One to a player, since the player hands each frame to one reader. `size` is null until the first frame. Close it with the player: it does not close the player itself.
