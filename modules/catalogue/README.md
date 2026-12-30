# catalogue

Answers [`catalogue-api`](../catalogue-api/README.md): opens the sources, runs the search, reads the pages and hands installs on. It knows no source by name and draws nothing.

## Putting it into an assembly

Bring `CatalogueModule` in, and at least one source beside it. It takes these from the services:

| Name                     | Why                                                                              |
|--------------------------|----------------------------------------------------------------------------------|
| `TakenContributions`     | The sources the modules brought. Without it the catalogue is empty.              |
| `PackRepository`         | Required. The installed packs a search can be aimed at.                          |
| `PackInstalls`           | Optional, of `nexira.pack.mods`. Installing into a pack and what it already has. |
| `InstanceContentScanner` | Optional. What the archive of an installed file says of itself.                  |

`nexira.packs` and `nexira.pack.mods` are used where they are there. Without them everything is listed and nothing can be installed.

## What to know

- **Nothing is asked of a source while nobody looks.** The search starts with the first `ShowResults` and stops with the last `HideResults`. What it found is kept.
- **It waits 200 ms after the last letter** before it asks.
- **It offers what it opened as `PackSources` and `ProjectSources`,** for a module that reads a source without going through a page.
- **`ProjectIcons` is the picture of a file's project,** asked of the source the project is of, or, where only the file is known, of the one Browse searches its type in. An answer is kept for a week, and a failure is thrown and not kept.
- **An install outlives its window.** It runs on the app's work.
