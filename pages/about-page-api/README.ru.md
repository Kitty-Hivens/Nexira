# about-page-api

Контракт страницы о лаунчере: то, против чего компилируется другой модуль, чтобы её открыть. Отвечает [`about-page`](../about-page/README.ru.md).

```kotlin
val show = rememberScopedCommand(PagesKeys.Show)
show?.invoke(Show(AboutPage.Screen))
show?.invoke(Show(AboutPage.Licenses))
```

| Имя                    | Что это                                                           |
|------------------------|-------------------------------------------------------------------|
| `AboutPageApi.ID`      | `nexira.about.page`, по нему модуль называют манифест и документ. |
| `AboutPageApi.VERSION` | Версия контракта. Минорный шаг только добавляет.                  |
| `AboutPage.Screen`     | Экран, которым показывается страница, `about`.                    |
| `AboutPage.Licenses`   | Экран лицензий, `licenses`, открывается из подвала страницы.      |
