# toolkit-compose

Compose answering [`toolkit-api`](../toolkit-api/README.md): runs an interface written in Compose in a window of the host, with no AWT window and no loop of its own.

## Using it

```kotlin
val toolkit = ComposeToolkit(platform, Cursors.found, clipboard)
val root = toolkit.open(window, target, ComposeUi { Shell() })
```

The cursor and the clipboard are optional. Without a cursor provider the pointer keeps the desktop's shape, and without a clipboard a field copies nowhere and pastes nothing.

| Member           | What it is                                                   |
|------------------|--------------------------------------------------------------|
| `ComposeToolkit` | the toolkit, one for the application, opened once per window |
| `ComposeUi`      | what it is given to draw, a wrapper round the composable     |

The root it opens answers every member of `ToolkitRoot`. `takesPress` is read off the semantics every tree of the window describes itself in, the window's own and each layer's: a node that can be clicked, long clicked, typed into, set to a value or dismissed takes the press where it is placed.

## What to know

- `ComposeToolkit.kt` is the one file in the launcher that reaches into Compose's internals. A Compose bump that moves one of them breaks that file and its frame test, and nothing else. Anything written in public Compose goes in another file.
- A frame is drawn only when something asked for one. The recomposer asks the platform rather than running a loop, so an idle interface costs nothing.
- Everything runs on the platform's thread, the work Compose puts off included.
- A control that takes the pointer without saying so in its semantics is not seen by `takesPress`. That is a fault of the control, for a screen reader as much as for the window's frame.
