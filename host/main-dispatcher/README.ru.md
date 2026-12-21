# main-dispatcher

Переводит `Dispatchers.Main` из kotlinx на `Platform.main`, поток, на котором рисуется интерфейс.

## Как подключить

```kotlin
dependencies {
    runtimeOnly(project(":host:main-dispatcher"))
}
```

Вызывать ничего не нужно. После подключения `withContext(Dispatchers.Main) { }` и `Dispatchers.Main.immediate` выполняются на потоке платформы.

## Что важно знать

- Сборка подключает его один раз, рядом со своим провайдером платформы. Без него `Dispatchers.Main` на десктопе такой, какой найдёт kotlinx: с `kotlinx-coroutines-swing` на classpath это поток событий AWT, без ничего первый вызов падает.
- `Platform.found` читается при первой отправке задачи, а не когда kotlinx создаёт диспетчер: первое чтение запускает оконную систему, и его место на главном потоке процесса.
- Его приоритет загрузки выше, чем у `kotlinx-coroutines-swing` и JavaFX, так что он побеждает, если они всё же остались на classpath.
- Только для десктопа. На Android `Dispatchers.Main` даёт главный looper из `kotlinx-coroutines-android`.
