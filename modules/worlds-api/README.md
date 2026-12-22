# worlds-api

The worlds and the servers of an installed pack.

## Using it

```kotlin
dependencies {
    implementation(project(":modules:worlds-api"))
}
```

Show them the way the launcher does, by placing the widget of whatever module draws them:

```kotlin
val worlds = LocalWidgetRegistry.current[WorldsWidgets.Pack]

worlds?.Render(packWorldsWidget("my.page.worlds", packId))
```

Or read them:

```kotlin
val packs by rememberSource(WorldsKeys.Packs)
val read = rememberCommand(WorldsKeys.Read)

LaunchedEffect(packId) { read(packId) }

when (val worlds = packs[packId]?.worlds) {
    is Shelf.Read -> worlds.items.forEach { Text(it.name) }
    Shelf.Unreadable -> Text("The saves folder cannot be read")
    Shelf.Unread, null -> Spinner()
}
```

| Key     | What it carries                                              |
|---------|--------------------------------------------------------------|
| `Packs` | The worlds and the servers of every pack asked about, by id. |
| `Read`  | Reads one pack, again where it was read before.              |

## What to know

- **Nothing is read until somebody asks.** After that a pack is read again by itself when its game ends.
- **The worlds and the servers fail apart**, so one damaged file does not hide the other.
- **A world with `readable = false` is there** and says nothing but its folder: its file and the game's copy of it are both damaged.
- **`Server.direct` is a server joined by address.** The game keeps it in the same file and does not show it in its list.

## What answers it

The [`worlds`](../worlds/README.md) module, and [`worlds-nx`](../worlds-nx/README.md) draws it. A module outside this tree names the API in its manifest as `nexira.worlds=1.0`.
