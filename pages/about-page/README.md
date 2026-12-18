# about-page

The page about the launcher in the nx look. By default it is one sheet, the colophon: the feather, the name and the motto written by hand, which build this is and where the launcher lives, who made it and who helped, and what it is built with and runs on. It answers [`about-page-api`](../about-page-api/README.md).

## Opening it

From any module that names `about-page-api` and `pages-api`:

```kotlin
val show = rememberScopedCommand(PagesKeys.Show)
show?.invoke(Show(AboutPage.Screen))
```

Where the page is not brought in, the screen is not there and nothing opens.

## Putting it into an assembly

Bring `AboutPageModule` in like any other compiled module. It contributes the screen `about` to the pages and the widgets that draw it.

| Name                     | Why                                                                                  |
|--------------------------|--------------------------------------------------------------------------------------|
| `nexira.pages`           | Required. The page is one of the pages.                                              |
| `nexira.nx.ui`           | Required. What it draws with.                                                        |
| `nexira.app.information` | Used. The launcher's name, its version, its repository and when its commit was made. |
| `nexira.system`          | Used where it is there. Without the machine's facts the system part is left out.     |
| `nexira.update`          | Used where it is there. Without it the sheet offers no newer version.                |
| history, words, looks    | Used where they are there: the way back, the page's words, the look of the kit.      |

## The screen and its widgets

`screen.about` has three slots: `sheet`, the width of the page, and under it the columns `left` and `right`. A part with nothing in it takes no room, so the sheet alone fills the page and so do the columns alone.

| Widget              | What it draws                                                                     |
|---------------------|-----------------------------------------------------------------------------------|
| `about.colophon`    | The whole page as one sheet. What the standard document puts in `sheet`.          |
| `about.logo`        | The feather, the name, the build date and the motto, as a card.                   |
| `about.credits`     | Who made the launcher, who tested it, the thanks to the player and the libraries. |
| `about.system.card` | The machine the launcher runs on.                                                 |
| `about.links.card`  | The repository, the issues and the releases.                                      |

The cards are there for a page laid out by hand, and draw from the same pieces as the colophon.

## The licences

A press on the licences at the foot of the sheet opens them over the page, as a dialog of the kit: a list on the left and the text of the one chosen on the right where the window is of the kit's expanded width, the list and the text in turn on a narrower one. Each entry has its mark and its licence's tag. The panel beside the list shows what the licence allows, what it requires and where it stops, in three columns, and its whole text set as a document. What other modules carry, the libraries of the class path and the licenses' texts come from [`app-notices-api`](../../modules/app-notices-api/README.md), which reads what the assembly's build wrote. It holds the launcher's GPLv3 with a link to the source of this version, its tag or the commit it was built from, what the launcher is built with in one sentence, and each font this module carries, shown at work, with its OFL. The GPLv3 text is the repository's own `LICENSE`, copied into the module's resources by its build. This module names its own two faces in its `third-party.json`.

## The faces it writes by hand in

The motto and the thanks to the player are set in Marck Script, and in Yuji Syuku in Japanese, both under the OFL with their licences in `composeResources/files`. Marck Script is shipped whole, since its licence reserves its name for an unchanged copy. Yuji Syuku is cut to the characters of those Japanese lines alone: a change to `aboutDescription`, `aboutThanksUsersLead` or `aboutThanksUsersWhy` in `ja.properties` needs the cut made again, described at `scriptFace`, and `ScriptFaceTest` fails until it is.
