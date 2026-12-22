# worlds-api

Миры и серверы установленной сборки.

## Как пользоваться

```kotlin
dependencies {
    implementation(project(":modules:worlds-api"))
}
```

Показать их так же, как лаунчер, поставив виджет того модуля, который их рисует:

```kotlin
val worlds = LocalWidgetRegistry.current[WorldsWidgets.Pack]

worlds?.Render(packWorldsWidget("my.page.worlds", packId))
```

Или прочитать самому:

```kotlin
val packs by rememberSource(WorldsKeys.Packs)
val read = rememberCommand(WorldsKeys.Read)

LaunchedEffect(packId) { read(packId) }

when (val worlds = packs[packId]?.worlds) {
    is Shelf.Read -> worlds.items.forEach { Text(it.name) }
    Shelf.Unreadable -> Text("Папка сохранений не читается")
    Shelf.Unread, null -> Spinner()
}
```

| Ключ    | Что несёт                                                  |
|---------|------------------------------------------------------------|
| `Packs` | Миры и серверы каждой сборки, о которой спросили, по id.   |
| `Read`  | Читает одну сборку, в том числе повторно.                  |

## Что важно знать

- **Пока никто не спросил, ничего не читается.** Потом сборка перечитывается сама, когда её игра закончилась.
- **Миры и серверы отказывают порознь**, так что один повреждённый файл не прячет другой.
- **Мир с `readable = false` существует**, но известна только его папка: повреждены и его файл, и копия, которую держит игра.
- **`Server.direct` это сервер, на который зашли по адресу.** Игра хранит его в том же файле и в своём списке не показывает.

## Кто отвечает

Модуль [`worlds`](../worlds/README.ru.md), а рисует их [`worlds-nx`](../worlds-nx/README.ru.md). Модуль вне этого дерева называет API в своём манифесте как `nexira.worlds=1.0`.
