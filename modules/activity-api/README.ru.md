# activity-api

Чем занят лаунчер, как модулю рассказать о своей работе и что выделено на экране.

## Как подключить

```kotlin
dependencies {
    implementation(project(":modules:activity-api"))
}
```

Прочитать список и подействовать на него:

```kotlin
val activities by rememberSource(ActivityKeys.Feed)
val perform = rememberCommand(ActivityKeys.Perform)

activities.forEach { Row(it, onCancel = { perform(ActivityRequest(it.key, ActivityAction.Cancel)) }) }
```

Рассказать о своей работе: объявить источник приложения с её списком и внести `ActivitySource`, который его называет.

```kotlin
object BackupActivities : ActivitySource {
    override val id = "backup.activities"
    override val label = "backup.name"
    override val key = SourceKey<List<ActivityReport>>("backup.activities")
}

ActivityReport(
    key = world.id,
    kind = ActivityKind.Other,
    title = world.name,
    phase = ActivityPhase.Running(done, total),
    actions = mapOf(ActivityAction.Cancel to ActivityCall("backup.cancel", world.id)),
)
```

| Ключ             | Уровень    | Что несёт                                                        |
|------------------|------------|------------------------------------------------------------------|
| `Feed`           | приложение | Работа всех модулей, идущая и только что завершённая.            |
| `Perform`        | приложение | Действие, которое предлагает запись списка.                      |
| `Selection`      | окно       | Что выделено на экране. Публикует сам экран.                     |
| `ActOnSelection` | окно       | Действие над выделением. Отвечает экран, который его публиковал. |

## Что важно знать

- **Источник перечисляет то, что есть, целиком**, при каждом изменении. Работа, которая шла и пропала из списка, закончена.
- **Завершённое можно продолжать перечислять.** Конец, который уже видели или убрали, второй раз не показывают.
- **`lasting = false`** для конца, который перестаёт быть правдой, когда его больше нет в списке: проверка раньше падала, а теперь проходит. Любая другая ошибка остаётся, пока её не уберёт человек.
- **Действие это идентификатор команды приложения, которая берёт строку, и сама строка.** Выполняется через реестр команд.
- **`title` это имя, а не предложение**, секреты из него не вычищают. `detail` и `reason` это машинный текст, из них вычищают.
- **Выделение публикуют через `PublishSource` и `PublishCommand`** из самого экрана, тогда оба уходят вместе с ним.

## Кто отвечает

Модуль [`activity`](../activity/README.ru.md). Модуль вне этого дерева называет API в своём манифесте как `nexira.activity=3.0`.
