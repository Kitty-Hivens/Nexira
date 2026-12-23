# pack-page-card

A style of [an installed pack's page](../pack-page/README.md): the banner as a card with the pack's name, facts and launch on it, the names of the sections on a plate under it, and the section on a plate of its own. It is the look the page had up to 2.5.2.

## Using it

Name `nexira.pack.page.card` in the document. The style is then offered in the settings, under Interface, beside the page's own, and is drawn once chosen.

## What to know

- **It holds nothing of the page.** The sections, the settings and the launch are `pack-page`'s, so what is fixed there is fixed here.
- **A window lower than 480 dp gets a card without its banner**, in one row, so the section keeps the room.
- **A narrow card gives up the hours, then the source**, and the launch becomes its sign alone.
- **The corners are the look's.** With `shape-rounded` they are the ones 2.5.2 had.
