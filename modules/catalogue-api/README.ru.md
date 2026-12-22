# catalogue-api

Что можно установить: поиск, фильтры, страница проекта или сборки и просьба установить. На этом же контракте пишется источник сборок.

## Как пользоваться

```kotlin
dependencies {
    implementation(project(":modules:catalogue-api"))
}
```

Поиск идёт, только пока его кто-то показывает, поэтому скажите, что показываете:

```kotlin
val results = rememberScopedSource(CatalogueKeys.Results).valueOrNull()
val show = rememberScopedCommand(CatalogueKeys.ShowResults)
val hide = rememberScopedCommand(CatalogueKeys.HideResults)

DisposableEffect(show, hide) {
    show?.invoke("my.browse")
    onDispose { hide?.invoke("my.browse") }
}
```

Ключи стоят на трёх уровнях, и уровень говорит, сколько бывает таких вещей.

| Уровень    | Ключи                                  | Что несут                                                                                     |
|------------|----------------------------------------|-----------------------------------------------------------------------------------------------|
| Приложение | `Sources`, `Tags`, `Names`             | Откуда берутся сборки, из чего строятся фильтры и как назывались открытые страницы.           |
| Окно       | `Browse`, `Results`                    | Что ищут и что нашлось. Два окна ищут независимо.                                             |
| Окно       | `InstallChoice`, `OpenProject`         | Установка, которая спрашивает куда, и проект открытой страницы.                               |
| Страница   | `ProjectPage`, `BuildPage`, `PackPage` | По одной странице. Null, пока её не показали через `ShowProject`, `ShowBuild` или `ShowPack`. |

| Чтобы                         | Вызовите                                                                                           |
|-------------------------------|----------------------------------------------------------------------------------------------------|
| Изменить поиск                | `SetKind`, `SetOrigin`, `SetQuery`, `SetSort`, `ToggleFilter`, `ExcludeFilter`, `ClearFilters`     |
| Прочитать дальше или заново   | `MoreResults`, `RetryResults`                                                                      |
| Запомнить место в списке      | `ScrollResults`                                                                                    |
| Открыть страницу без ожидания | `WarmPack`, `WarmProject`, пока указатель стоит на карточке                                        |
| Установить                    | `ChooseInstall`, затем `InstallInto` или `InstallNewPack`, либо `InstallResult` в выбранную сборку |

## Как написать источник

Для сборок реализуйте `PackSourceContribution`, для модов, ресурспаков и шейдеров `ProjectSearchContribution`, и перечислите их среди contributions своего модуля. Jar перечисляет их в `META-INF/services`.

- **Id даётся навсегда.** По нему находят установленные сборки.
- **`packType` решает, кто ищет ваши сборки.** Если он назван, они идут через поиск проектов с его фильтрами. Если null, через ваш `PackListing.search`.
- **Поставьте `paged` в false**, если один ответ и есть весь список.
- **Источник только перечисляет.** Установку и обновление приносит модуль, вкомпилированный в лаунчер, а что из этого есть, говорит `SourceView.abilities`.

## Что важно знать

- **Любая подпись источника это ключ** к словам модуля, который его принёс, `SourceView.module`. `label` для переключателя, `place` для предложения: `Hivens` и `Зеркало Hivens`.
- **Рисуйте старые результаты, пока нет новых.** Если очищать страницу на каждую букву, она мигает.
- **Фильтров, которых у источника нет, нет и в `Browse`.** Рисуйте то, что предлагает view, и ничего по имени.
- **Канал сборки это `VersionChannel.of(build.versionType, build.versionNumber)`.** Сборка без канала или с незнакомым каналом читается как канал, который подразумевает её номер.

## Кто отвечает

[`catalogue`](../catalogue/README.ru.md) поверх [`source-mirror`](../source-mirror/README.ru.md) и [`source-modrinth`](../source-modrinth/README.ru.md). Модуль вне этого дерева называет API в своём манифесте как `nexira.catalogue=7.0`.
