# rails

The frame a composition is arranged in, as widgets with slots, and the entries of the left rail.

## Widgets

| Kind                     | What it is                                                                                       |
|--------------------------|--------------------------------------------------------------------------------------------------|
| `appshell.region.body`   | Holds the rails and the centre in a row, in the slot `content`.                                  |
| `appshell.region.left`   | The rail of entries, slots `top` and `bottom`. Its props say how the active entry is marked.     |
| `appshell.region.center` | The content between the rails, slots `layers`, `body` and `bottom`. It publishes where it stands. |
| `appshell.region.right`  | The panel on the right, slots `main` and `bottom`. Folded by `appshell.rail.right.toggle`.       |
| `nav.entry`              | An entry by its `target`: one of the launcher's screens, the console, the sign-out.              |
| `nav.screen`             | An entry that opens any screen, by the screen's id in `screen`.                                  |

## Things to know

- **An entry whose screen no module brings is not drawn.** The same goes for the console and the sign-out.
- **Under 980 dp the right rail folds away.** On a phone it opens over the content instead, and the title bar shows a button for it.
- **A widget of another module can be an entry**, see `rails-api`.
