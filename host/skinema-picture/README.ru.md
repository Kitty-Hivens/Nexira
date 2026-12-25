# skinema-picture

Картинка плеера skinema в виде, который рисует Compose, для обоев и для видео:

```kotlin
val picture = remember(player) { PlayerPicture(player) }
LaunchedEffect(picture) { picture.follow() }
Image(picture.painter, contentDescription = null)
```

На плеер нужна одна такая: каждый кадр плеер отдаёт одному читателю. `size` равен null до первого кадра. Закрывайте её вместе с плеером, сам плеер она не закрывает.
