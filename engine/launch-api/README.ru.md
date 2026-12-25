# launch-api

На каком этапе запуск игры, с чем игры запускаются по умолчанию и контракт, по которому приносят загрузчик модов.

## Как пользоваться

```kotlin
dependencies {
    implementation(project(":engine:launch-api"))
}
```

```kotlin
val launch = rememberScopedSource(LaunchKeys.Launch).valueOrNull()
val defaults = rememberScopedSource(LaunchKeys.Defaults).valueOrNull()
val update = rememberScopedCommand(LaunchKeys.UpdateDefaults)

update?.invoke(SettingsChange { it.copy(memoryMb = 4096) })
```

| Ключ             | Что несёт                                                                                                           |
|------------------|---------------------------------------------------------------------------------------------------------------------|
| `Launch`         | Единственный запуск, который лаунчер ведёт одновременно: простой, подготовка, загрузка, игра, остановка или ошибка. |
| `Defaults`       | `LaunchDefaults`: память, аргументы JVM и окно для сборки, у которой не задано своё.                                |
| `UpdateDefaults` | Их изменение. Действует со следующего запуска, идущую игру не трогает.                                              |

Все три стоят на уровне приложения. Запустить и остановить сборку можно командами API сборок, потому что запускают именно сборку.

## На чём может работать сборка

`RuntimeChoices` это служба запуска на уровне приложения. Модуль, который использует этот API, берёт её там, где создаёт свои службы:

```kotlin
val runtimes = services.find<RuntimeChoices>()   // null, если документ не подключил запуск

runtimes?.gameVersions()                         // все версии Minecraft, новые первыми
runtimes?.loaders("1.20.1")                      // загрузчики, которые для неё принесли модули
runtimes?.loaderVersions("forge", "1.20.1")      // версии, которые публикует один из них
runtimes?.javaMajor("1.12.2", "cleanroom", "0.7.21-alpha")  // Java, на которой она запустится, здесь 25
```

`gameVersions` и `loaderVersions` спрашивают сеть и бросают ошибку, если она не ответила.

## Что важно знать

- **Своё значение сборки важнее.** Чтобы показать, с чем она запустится, сложите её запись со значениями по умолчанию, а не показывайте что-то одно.
- **Java по умолчанию нет.** Версию объявляет загрузчик сборки, и одна Java на всех запустила бы загрузчик для Java 8 на более новой.
- **`Failed.code` это слово, а не фраза.** Текст подберите по нему сами и будьте готовы к незнакомым кодам.

## Как принести загрузчик модов

Реализуйте `LoaderContribution` и перечислите его среди contributions своего модуля. Jar перечисляет его в `META-INF/services/dev.hivens.launch.api.loader.LoaderContribution`.

```kotlin
object MyLoader : LoaderContribution {
    override val id = "my.loader"
    override val label = "my.loader.name"
    override val loader = "myloader"
    override fun open(services: LevelServices, setup: LoaderSetup): LoaderResolver = MyResolver(setup)
}
```

- **`loader` даётся навсегда.** Под этим именем, строчными буквами, загрузчик записан в сборке.
- **Библиотеки он не скачивает.** Он говорит, что и откуда нужно положить, а кладёт запуск. Свой сайт или maven загрузчик читает через `LoaderSetup.fetch`.
- **`LoaderSetup.installer` бывает null.** Если без официального установщика не обойтись, бросьте `LoaderRefused`, пока ничего не записано. Лаунчер узнаёт его по типу и говорит об этом на языке интерфейса.

## Кто отвечает

[`launch`](../launch/README.ru.md). Модуль вне этого дерева называет API в своём манифесте как `nexira.launch=1.5`.
