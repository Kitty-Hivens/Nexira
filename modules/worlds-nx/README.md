# worlds-nx

The worlds and the servers of a pack, drawn with the kit over [`worlds-api`](../worlds-api/README.md).

## Using it

Add `nexira.worlds.nx` to the build. The pack page then has its tab for them, and any other page places the widget by kind:

| Kind          | What it draws                                                |
|---------------|--------------------------------------------------------------|
| `worlds.pack` | The worlds and the servers of the pack in `PackWorldsProps`. |

## What to know

- **One JVM jar for the desktop and the phone**, with no platform code of its own.
- **A press on a tile starts the pack right on that server or in that world**, with `PackKeys.LaunchInto`. The sign of it stands on the picture of the tile and turns into what is in the way: the game is starting, it runs, another one does. A world in a version with no argument for it, a damaged one and every tile of a build with no packs start nothing and have no sign.
- **It scrolls by itself**, so give it a bounded height.
- **It reads the pack each time it is opened**, and keeps what was read on screen until the new answer.
- **The servers whose tiles are in view are asked each minute** who plays on them, while the window has the focus. One joined by its address is not asked. Where nothing answers `WorldsKeys.Statuses` a tile is the name and the address alone.
- **A state keeps the shape of the list.** Unread, empty and unreadable are ghosts of the tiles, with what happened written on the first one. Nothing there takes the lead or the error colour.
- **Dates are in the interface's language** and in the machine's time zone.
