# pages-api

What another module compiles against to bring a screen, open a page and read what a composition shows. [`pages`](../pages/README.md) answers it.

## Use

Name `nexira.pages`. A module brings a screen as a contribution, with the widget that draws it:

```kotlin
ScreenContribution("wardrobe", "wardrobe.title", WidgetKind("screen.wardrobe"), icon = "checkroom")
```

Anything in the composition opens it:

```kotlin
val show = rememberScopedCommand(PagesKeys.Show)
show?.invoke(Show(ScreenId("wardrobe")))
```

## Keys

| Key                  | What it is                                                                      |
|----------------------|---------------------------------------------------------------------------------|
| `PagesKeys.Show`     | Opens a screen, with the values its page reads.                                 |
| `PagesKeys.Present`  | Shows a history entry as it is, for whatever keeps a history.                   |
| `PagesKeys.Rewrite`  | Rewrites values of the page shown.                                              |
| `PagesKeys.Shown`    | The page shown, a screen shown over another page included.                      |
| `PagesKeys.Standing` | The page the composition stands on: the one shown, or the one under an overlay. |
| `PagesKeys.Screens`  | The screens the modules brought.                                                |
| `PagesKeys.Start`    | The screen the composition starts on.                                           |
| `PagesKeys.Opened`   | Told of every page opened. A history answers it.                                |
| `PagesKeys.Resume`   | The page an interface drawn anew goes on from. A history answers it.            |
| `PagesKeys.Kept`     | The pages that can still be brought back. A history answers it.                 |
| `PageKeys.Entry`     | What the page is drawn for, on the level of the page.                           |
| `PageKeys.SetName`   | Says what the page is called.                                                   |

## Things to know

- **`Shown` and `Standing` differ under an overlay**, a screen with `ScreenPresentation.Overlay`. Arrange what stands around the pages by `Standing`, so that nothing moves as the settings open over them. Act on the page a person looks at by `Shown`.
- **`Standing` is null where nothing is under the overlay**, as when an interface starts over on one.
- **A page reads its values through `PageValue`**, declared once and used by whoever opens the page and by the page.
- **`ScreenId.section` makes the `Show` of a rail's entry**, which cuts the history back to the start for a page and leaves it alone for an overlay.
