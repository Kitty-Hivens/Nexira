# raster-android

Кодек растровых изображений на Android: графическая библиотека Android (`BitmapFactory`) отвечает на [`raster-api`](../raster-api/README.ru.md).

## Как пользоваться

По имени его никто не называет. Положите его на classpath Android, и `Rasters.found` ответит им:

```kotlin
getByName("androidMain") {
    dependencies {
        runtimeOnly(project(":modules:raster-android"))
    }
}
```

## Что важно знать

- **Только Android.** `BitmapFactory` нигде больше нет, поэтому у модуля нет JVM-цели.
- **Сначала читается заголовок** (`inJustDecodeBounds`), так что картинка сверх пределов ничего не выделяет.
- **Пиксели возвращаются без премультипликации.** Android хранит bitmap премультиплицированным, а `getPixels` отдаёт ARGB без премультипликации.
- **На устройстве ещё не запускался.** Модуль собирается и упакован со своей записью сервиса. Первый запуск на телефоне ещё впереди.
