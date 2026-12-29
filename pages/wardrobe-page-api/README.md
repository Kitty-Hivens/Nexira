# wardrobe-page-api

What another module compiles against to open the wardrobe page. [`wardrobe-page`](../wardrobe-page/README.md) answers it.

```kotlin
val show = rememberScopedCommand(PagesKeys.Show)
show?.invoke(Show(WardrobePage.Screen))
```

| Member                    | What it is                                                        |
|---------------------------|-------------------------------------------------------------------|
| `WardrobePageApi.ID`      | `nexira.wardrobe.page`, what a manifest names it by               |
| `WardrobePageApi.VERSION` | the version, 2.0                                                  |
| `WardrobePage.Screen`     | the screen the page is shown as, `wardrobe`                       |

A module that opens the page names this API in `uses`: where the page is not brought in, the screen is not there and nothing opens.
