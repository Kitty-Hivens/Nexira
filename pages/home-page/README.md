# home-page

The page the launcher opens on, and the widgets it is made of.

## Using it

Add `nexira.home.page` to the build. `screen.home` draws the page with whatever stands in its slot `main`. The shipped one holds:

| Kind             | What it draws                                                                                    |
|------------------|--------------------------------------------------------------------------------------------------|
| `home.new.empty` | What there is to do with no packs. Not there once there is one.                                  |
| `home.stage`     | The packs played last on a shelf, and the one picked of them with its colours, launch and facts. |
| `home.places`    | The worlds and the servers of the pack picked. Not there for a pack with neither.                |
| `home.updates`   | A new launcher and the builds waiting for packs. Not there while nothing is new.                 |
| `home.news`      | The entries of the first news channel that have a picture.                                       |
| `library.packs`  | Every pack there is, from [`library-page`](../library-page/README.md).                           |

The other `home.new.*` widgets are for a home somebody arranges: the last pack as a name or as a banner, the library as a list, a shelf or spines.

## What to know

- **The bands follow the pick.** A click on the shelf picks a pack, a click on the picked one opens its page.
- **A press on a world or a server starts the pack right there**, and opens the pack's page where its version of the game has no way to. Whether it can start is the word of its launch control.
- **The shelf stays at the pick** as the window or the order of the packs changes, until somebody scrolls it. The next pick takes it back.
- **`HomeParts.kt` holds the parts of a band**: its heading with the arrows, the card in two tones, the card with a picture. A new band is a `Band` with cards in it. The big launch, the facts and the colours of a pack are in `pack-ui-kit`.
- **A pack with no banner has a cover of its name** on its two colours. The player's screenshots are not used for it: they hold the F3 screen, with the machine and the coordinates on it.
- **The order is the last played first**, one comparator (`RecentFirst`) for every widget here.
- **A saved home takes the stage once**, where it was still the home as shipped. An arranged one stays.
