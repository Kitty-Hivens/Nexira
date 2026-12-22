# pack-page

The page of an installed pack: its picture across the window with its name on it, its launch and its facts under that, and its sections: content, files, worlds and logs. The settings of the pack open over it.

## Using it

A document that names `nexira.pack.page` brings it in. The page is opened with `PackPage.show(id)` of `pack-page-api`.

## What to know

- **`PackHeader` folds.** A section that scrolls takes the picture down to a strip with the name before the list moves, and opens it again at the top of the list (`HeaderFold`). A section must scroll through Compose's nested scroll for that.
- **`PackHeaderSize` decides by the window**, not by the device: a low window has the strip alone, with the launch in it, and a laptop's height or a narrow window gets the small controls.
- **One plane is under every section.** A section draws on it and brings no panel of its own around itself.
- **The worlds are another module's widget** (`WorldsWidgets.Pack`). Where nothing draws it there is no tab.
- **What launches, what a pack looks like and what is said of it is `pack-ui-kit`'s**, so the home and this page say the same.
