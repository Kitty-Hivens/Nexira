# pack-page

The page of an installed pack: its picture across the window with its name on it, its launch and its facts under that, and its sections: content, files, worlds and logs. The settings of the pack open over it.

## Using it

It is there in a build that carries `nexira.pack.page`. The page is opened with `PackPage.show(id)` of `pack-page-api`.

## Adding a style

A style is the header, the names of the sections and what they stand on. The rest of the page is the same in every style. A module brings one:

1. A widget draws the page whole. It reads `PackPageKeys.Page`: which pack this is, its sections and the one on screen. The pack itself is `PackKeys.Library`'s, and its launch `rememberLaunchControl` of `pack-ui-kit`'s.
2. It places `PackPageWidgets.Section`, and `PackPageWidgets.Note` where the page is `noted`, each by its kind.
3. It fires `PackPageKeys.ShowSection` and `PackPageKeys.OpenSettings`.
4. `packPageStyle(id, label, kind)` among the module's contributions names that widget as a style. A jar brings a `PackPageStyleContribution` of its own class.

`pack-page-api` is all it is compiled against. Nothing of this module is.

The person chooses one in the settings, under Interface, where the row is there once there is more than one style. The choice is kept in `settings/pack.page.json`. For an example see [`pack-page-card`](../pack-page-card/README.md).

## What to know

- **Until one is chosen the page is drawn as the stage** (`StagePage.kt`), which also stands in for a style whose module is gone. What follows is about it.
- **`PackHeader` folds.** A section that scrolls takes the picture down to a strip with the name before the list moves, and opens it again at the top of the list (`HeaderFold`). A section must scroll through Compose's nested scroll for that.
- **`PackHeaderSize` decides by the window**, not by the device: a low window has the strip alone, with the launch in it, and a laptop's height or a narrow window gets the small controls.
- **One plane is under every section.** A section draws on it and brings no panel of its own around itself.
- **The worlds are another module's widget** (`WorldsWidgets.Pack`). Where nothing draws it there is no tab.
- **What launches, what a pack looks like and what is said of it is `pack-ui-kit`'s**, so the home and this page say the same.
