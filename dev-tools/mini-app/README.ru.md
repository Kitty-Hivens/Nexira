# mini-app

Наименьшее приложение на нашем оконном слое, чтобы пробовать интерфейс: одно окно с вашим содержимым.

## Как пользоваться

```kotlin
dependencies {
    implementation(project(":dev-tools:mini-app"))
}
```

```kotlin
fun main() = miniApp("Стенд") { Text("привет") }
```

Окно, отрисовка, указатель, буфер обмена и диалоги файлов уже есть. Не называйте их провайдеров в стенде, для этого мини-приложение и существует.

## С модулями

```kotlin
MiniModules(modules = listOf(MyModule), data = AppFiles.found.folder, offered = listOf(Greeter::class)) {
    single { Greeter() }
}.use { modules ->
    miniApp("Стенд") { modules.Provide { MyScreen() } }
}
```

`MiniModules` поднимает вкомпилированные модули с их ключами, без документа и без виджетов. На первом модуле, чьи ключи не подошли, останавливается и называет его.

В блоке объявлено то, что отвечает само приложение, а `offered` говорит, что из этого доступно модулям. Некоторым модулям нужно немало: для гардероба и аккаунтов полный список есть в [`wardrobe-bench`](../wardrobe-bench/src/main/kotlin/dev/hivens/bench/wardrobe/Backend.kt).

## Что важно знать

- Вызывайте на том потоке, с которого начался процесс. Управление вернётся, когда окно закроют.
- Запускайте с `--enable-native-access=ALL-UNNAMED` и `-Djava.awt.headless=true`, а на macOS ещё и с `-XstartOnFirstThread`.
- Это для стендов, в поставку не входит.
