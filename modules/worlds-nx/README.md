# worlds-nx

The worlds and the servers of a pack, drawn with the kit over [`worlds-api`](../worlds-api/README.md).

## Using it

Name `nexira.worlds.nx` in the document. The pack page then has its tab for them, and any other page places the widget by kind:

| Kind          | What it draws                                                |
|---------------|--------------------------------------------------------------|
| `worlds.pack` | The worlds and the servers of the pack in `PackWorldsProps`. |

## What to know

- **One JVM jar for the desktop and the phone**, with no platform code of its own.
- **It scrolls by itself**, so give it a bounded height.
- **It reads the pack each time it is opened**, and keeps what was read on screen until the new answer.
- **The servers whose tiles are in view are asked each minute** who plays on them, while the window has the focus. One joined by its address is not asked. Where nothing answers `WorldsKeys.Statuses` a tile is the name and the address alone.
- **A state keeps the shape of the list.** Unread, empty and unreadable are ghosts of the tiles, with what happened written on the first one. Nothing there takes the lead or the error colour.
- **Dates are in the interface's language** and in the machine's time zone.
