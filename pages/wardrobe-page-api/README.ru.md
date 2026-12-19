# wardrobe-page-api

То, против чего компилируется другой модуль, чтобы открыть страницу гардероба. Отвечает за него [`wardrobe-page`](../wardrobe-page/README.ru.md).

```kotlin
val show = rememberScopedCommand(PagesKeys.Show)
show?.invoke(Show(WardrobePage.Screen))
```

| Член                      | Что это                                               |
|---------------------------|-------------------------------------------------------|
| `WardrobePageApi.ID`      | `nexira.wardrobe.page`, имя в манифесте и в документе |
| `WardrobePageApi.VERSION` | версия, 2.0                                           |
| `WardrobePage.Screen`     | экран, которым показывается страница, `wardrobe`      |

Модуль, который открывает страницу, называет этот API в `uses`: если страница не подключена, экрана нет и ничего не открывается.
