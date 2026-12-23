# about-page-api

The contract of the page about the launcher: what another module compiles against to open it. Answered by [`about-page`](../about-page/README.md).

```kotlin
val show = rememberScopedCommand(PagesKeys.Show)
show?.invoke(Show(AboutPage.Screen))
```

| Name                   | What it is                                                          |
|------------------------|---------------------------------------------------------------------|
| `AboutPageApi.ID`      | `nexira.about.page`, what a manifest names it by              .     |
| `AboutPageApi.VERSION` | The contract's version. A minor step only adds.                     |
| `AboutPage.Screen`     | The screen the page is shown as, `about`.                           |
