# source-modrinth

Modrinth as a source of the [catalogue](../catalogue-api/README.md), twice over: its modpacks, and its search of mods, resource packs, shaders and modpacks.

## Putting it into an assembly

Bring `ModrinthSourceModule` in beside `CatalogueModule`. It makes its client, its installer and its updater itself. The folder is the one `AppFiles` answers. From the services it takes the network (`HttpClientProvider`, `TransferEngine`), the caches (`CacheFactory`) and what any pack is worked on with (`PackRepository`, `RuntimeProvisioner`, `ModRoster`, `PackSnapshotService`, `ApplyJournal`). All of them are required.

## What to know

- **`.mrpack` is a format as well as a source.** A file of it imports with `PackKeys.ImportPack`, and the pack it makes is a local one.
- **Modpacks are searched as projects**, so the filters, orders and tags of the project search apply to them.
- **A pack listing is kept for five minutes**, in memory alone. After that the old answer is shown at once and the fresh one follows.
- **A pack is installed, updated and reattached, never repaired.** Modrinth publishes no list of a build's files to measure it against.
