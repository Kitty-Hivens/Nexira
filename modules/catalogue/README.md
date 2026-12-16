# catalogue

Answers [`catalogue-api`](../catalogue-api/README.md): opens the sources, runs the search, reads the pages and hands installs on. It knows no source by name and draws nothing.

## Putting it into an assembly

Bring `CatalogueModule` in, and at least one source beside it. It takes these from the services:

| Name                                                       | Why                                                                                           |
|------------------------------------------------------------|-----------------------------------------------------------------------------------------------|
| `TakenContributions`                                       | The sources the modules brought. Without it the catalogue is empty.                           |
| `IPackRepository`                                          | Required. The installed packs a search can be aimed at.                                       |
| `ModrinthClient`                                           | Required by the pages of a project and of a build.                                            |
| `ModInstaller`, `InstanceContentScanner`, `SmrtPackClient` | Optional. Installing from a page, what a pack already has, and what the mirror says of a mod. |

`nexira.packs` is used where it is there. Without it everything is listed and nothing can be installed.

## What to know

- **Nothing is asked of a source while nobody looks.** The search starts with the first `ShowResults` and stops with the last `HideResults`. What it found is kept.
- **It waits 200 ms after the last letter** before it asks.
- **An install outlives its window.** It runs on the app's work.
