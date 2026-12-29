# update-api

Собственное обновление лаунчера в том виде, в каком его читает любой модуль: где оно сейчас, какая версия собирается, по какой линии идёт и что выбрал человек. Ни Compose, ни типов лаунчера, так что любой визуал рисует его как хочет.

## Как пользоваться

```kotlin
dependencies {
    implementation(project(":modules:update-api"))
}
```

```kotlin
val view = rememberScopedSource(UpdateKeys.State).valueOrNull() ?: return
val settings = rememberScopedSource(UpdateKeys.Settings).valueOrNull()
val change = rememberScopedCommand(UpdateKeys.UpdateSettings)
change?.invoke(SettingsChange { it.copy(mode = LauncherUpdateMode.Ask) })
```

| Ключ                        | Что это                                                                                                       |
|-----------------------------|---------------------------------------------------------------------------------------------------------------|
| `UpdateKeys.State`          | Обновление как оно есть, `UpdateView`. `UpdatePhase.Unavailable` говорит, почему лаунчер обновлений не берёт. |
| `UpdateKeys.Check`          | Спрашивает сейчас, а не по плану, и сразу повторяет неудавшееся обновление.                                   |
| `UpdateKeys.Fetch`          | Скачивает обновление в фазе `Available`, пока не соберёт, и ещё раз готовит то, что в фазе `RolledBack`.      |
| `UpdateKeys.Restart`        | Перезапускает лаунчер на наборе в фазе `Ready`. В любой другой фазе ничего не делает.                         |
| `UpdateKeys.ShowDetails`    | Просит того, кто рисует обновление, показать подробности. `DetailsAsked` считает просьбы.                     |
| `UpdateKeys.Settings`       | Что выбрал человек, `LauncherUpdateSettings`: режим, канал, ночные сборки, нижняя граница.                    |
| `UpdateKeys.UpdateSettings` | Меняет выбор человека.                                                                                        |
| `UpdateKeys.Origin`         | Какой лаунчер работает, установленный или набор из обновления, `LauncherOrigin`. С версии 3.1.                |

## Что знать

- **Всё на уровне приложения**: обновление у лаунчера одно, какое бы окно ни спросило.
- **Обновление, которое не запустилось, это `UpdatePhase.RolledBack`** с причиной на языке человека, пока не выйдет другая версия. Не предлагайте его.
- **Более новая версия, которую не собирают для этого компьютера, это `UpdatePhase.NotBuiltHere`** с этой версией в `target`. Скажите об этом и ничего не предлагайте. С 4.0.
- **`ReleaseChannel.classify(version)` читает канал версии** по суффиксу, а `git describe` не на теге это `Dev`, сборка из исходников.
- **Отсутствие ключа тоже ответ.** В лаунчере, собранном без модуля обновления, этих ключей нет, и тот, кто их рисует, не рисует ничего.

## Что на него отвечает

[`update`](../update/README.ru.md). Модуль вне этого дерева называет API в манифесте как `nexira.update=4.0`.
