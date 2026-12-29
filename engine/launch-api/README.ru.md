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
| `Loaders`        | Все загрузчики модов, которые принесли модули: имя, знак и цвет каждого.                                            |
| `Defaults`       | `LaunchDefaults`: память, аргументы JVM и окно для сборки, у которой не задано своё.                                |
| `UpdateDefaults` | Их изменение. Действует со следующего запуска, идущую игру не трогает.                                              |

Все четыре стоят на уровне приложения. Служба модуля ключей не читает и берёт первое из `CurrentLaunch`: `services.find<CurrentLaunch>()?.view`, null, если запуска в приложении нет. Запустить и остановить сборку можно командами API сборок, потому что запускают именно сборку.

## На чём может работать сборка

`RuntimeChoices` это служба запуска на уровне приложения. Модуль, который использует этот API, берёт её там, где создаёт свои службы:

```kotlin
val runtimes = services.find<RuntimeChoices>()   // null, если документ не подключил запуск

runtimes?.gameVersions()                         // все версии Minecraft, новые первыми
runtimes?.loaders("1.20.1")                      // загрузчики, которые для неё принесли модули
runtimes?.loaderVersions("forge", "1.20.1")      // версии, которые публикует один из них
runtimes?.javaMajor("1.12.2", "cleanroom", "0.7.21-alpha")  // Java, на которой она запустится, здесь 25
runtimes?.mods("quilt", "1.20.1")                // чьи версии модов он запускает, чьи манифесты читает
runtimes?.loadingScreen("neoforge", "1.21.1")    // окно, которое он открывает, пока грузятся моды, или null
```

`gameVersions` и `loaderVersions` спрашивают сеть и бросают ошибку, если она не ответила.

`JavaRuntimes` это Java, которые лаунчер держит для игр: список, загрузка заранее и удаление с диска. На телефоне `services.find<JavaRuntimes>()` возвращает null.

## Что важно знать

- **Своё значение сборки важнее.** Чтобы показать, с чем она запустится, сложите её запись со значениями по умолчанию, а не показывайте что-то одно.
- **Java по умолчанию нет.** Версию объявляет загрузчик сборки, и одна Java на всех запустила бы загрузчик для Java 8 на более новой.
- **`Failed.code` это слово, а не фраза.** Текст подберите по нему сами и будьте готовы к незнакомым кодам.

## Как принести загрузчик модов

Реализуйте `LoaderContribution` и перечислите его среди contributions своего модуля. Jar перечисляет его в `META-INF/services/dev.hivens.launch.api.loader.LoaderContribution`.

```kotlin
object MyLoader : LoaderContribution {
    override val id = "my.loader"
    override val label = "My Loader"
    override val loader = "myloader"
    override fun open(services: LevelServices, setup: LoaderSetup): LoaderResolver = MyResolver(setup)
}
```

- **`loader` даётся навсегда.** Под этим именем, строчными буквами, загрузчик записан в сборке.
- **Библиотеки он не скачивает.** Он говорит, что и откуда нужно положить, а кладёт запуск. Свой сайт или maven загрузчик читает через `LoaderSetup.fetch`.
- **`LoaderSetup.installer` бывает null.** Если без официального установщика не обойтись, бросьте `LoaderRefused`, пока ничего не записано. Лаунчер узнаёт его по типу и говорит об этом на языке интерфейса.

### Что в нём особенного

За пределами своего модуля загрузчик никто не называет, поэтому обо всём, что он делает иначе, отвечает он сам. У каждого ответа есть значение по умолчанию, которое значит «ничего особенного», и спрашивают его каждый раз заново.

| Ответ                              | Зачем он                                                                                                                          |
|------------------------------------|-----------------------------------------------------------------------------------------------------------------------------------|
| `LoaderContribution.mods`          | Чьи версии модов он запускает, чьи манифесты читает, какие id закрывает сам и какие библиотеки распаковывает.                     |
| `LoaderContribution.loadingScreen` | Окно, которое он открывает, пока грузятся моды: для переключателя в настройках сборки.                                            |
| `LoaderContribution.movesToLwjgl3` | Что он запускает игру для LWJGL 2 на LWJGL 3: для тех, у чьего устройства нет нативов первой.                                     |
| `LoaderContribution.alsoCalled`    | Как его зовут другие форматы: `fabric-loader` в `.mrpack`.                                                                        |
| `LoaderContribution.look`          | Цвет и знак простыми данными. Без них загрузчик показан по имени.                                                                 |
| `LoaderResolver.start`             | Для готовой версии: через какие jar она стартует, её экраны, свойства, которые загрузили бы чужой код, и jar с ресурсами клиента. |

```kotlin
override fun mods(mcVersion: String) = LoaderMods(
    builds = listOf("myloader", "fabric"),   // сначала свои
    manifests = listOf("fabric"),
    satisfies = setOf("myloader_api"),
)
```

## Кто отвечает

[`launch`](../launch/README.ru.md). Модуль вне этого дерева называет API в своём манифесте как `nexira.launch=2.0`.
