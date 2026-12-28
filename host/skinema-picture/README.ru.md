# skinema-picture

Картинка плеера skinema в виде, который рисует Compose, для обоев и для видео:

```kotlin
val picture = remember(player) { PlayerPicture(player) }
LaunchedEffect(picture) { picture.follow() }
Image(picture.painter, contentDescription = null)
```

На плеер нужна одна такая: каждый кадр плеер отдаёт одному читателю. `size` равен null до первого кадра. Закрывайте её вместе с плеером, сам плеер она не закрывает. Создавать её можно на любом потоке.

`PlayerPicture(player, planes = true)` рисует из плоскостей, в которые декодирован кадр, через шейдер. Драйвер, который его не соберёт, ничего не нарисует и ничего не сообщит, поэтому оставьте человеку выключатель. `fromPlanes` говорит, так ли нарисован кадр на экране.
