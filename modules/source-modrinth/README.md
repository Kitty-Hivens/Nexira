# source-modrinth

Modrinth as a source of the [catalogue](../catalogue-api/README.md), twice over: its modpacks, and its search of mods, resource packs, shaders and modpacks.

## Putting it into an assembly

Bring `ModrinthSourceModule` in beside `CatalogueModule`. From the services it takes `ModrinthClient` and `CacheFactory` to list, and to install and update `MrpackInstaller`, `IPackRepository`, `PackSnapshotService`, `ApplyJournal`, `PlatformPaths` and `ModStraySweep`. All of them are required, since one service makes both halves.

## What to know

- **Modpacks are searched as projects**, so the filters, orders and tags of the project search apply to them.
- **A pack listing is kept for five minutes**, in memory alone. After that the old answer is shown at once and the fresh one follows.
- **A pack is installed, updated and reattached, never repaired.** Modrinth publishes no list of a build's files to measure it against.
