# raster-skia

Кодек растровых изображений для десктопа: Skia отвечает на [`raster-api`](../raster-api/README.ru.md). Читает PNG, JPEG, GIF и WebP в пиксели и пишет PNG, без java.desktop.

## Как пользоваться

По имени его никто не называет. Положите его на classpath, и `Rasters.found` ответит им:

```kotlin
dependencies {
    implementation(project(":modules:raster-api"))
    runtimeOnly(project(":modules:raster-skia"))
}
```

## Что важно знать

- **Работает тот Skia, что принёс Compose.** Здесь Skia подключён как `compileOnly`, поэтому кодек использует копию Compose. Процесс без Compose (тест, утилита) приносит `skiko-awt` и `skiko-awt-runtime-all` сам.
- **Масштабирование линейной фильтрацией** в премультиплицированную поверхность, обратно читается без премультипликации. Полупрозрачный цвет возвращается с точностью до двух единиц на канал.
- **У анимированной картинки берётся первый кадр.**

## Что предоставляет

`nexira.raster` 1.0, требует `nexira.raster.api` 1.0.
