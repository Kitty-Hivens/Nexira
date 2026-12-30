# source-mirror

The Hivens mirror as a source of the [catalogue](../catalogue-api/README.md). Lists its packs, and installs, updates, reattaches and repairs them.

## Putting it into an assembly

Bring `MirrorSourceModule` in beside `CatalogueModule`. It makes its client, its installer and its updater itself. The folder is the one `AppFiles` answers. From the services it takes the network (`HttpClientProvider`, `TransferEngine`), the caches (`CacheFactory`), what any pack is worked on with (`PackRepository`, `RuntimeProvisioner`, `ModRoster`, `PackSnapshotService`, `ApplyJournal`) and `ISettingsService`. `ReadingLanguage` is optional and says which languages a description is wanted in. Without it that is the language of the settings.

## What to know

- **The whole listing comes in one answer**, so `paged` is false, and a query is matched here and not on the server.
- **It has one filter, who built a pack:** the mirror itself or its community. Each card names its option in `facets`.
- **The build installed is the one picked.** The mirror's current build is never put in its place.
- **An install and an update say so** in a header of the manifest request they make anyway, `install` or `update`. The mirror counts downloads by it and is told nothing else. An update that had to ask for the latest build anew goes uncounted. No other read carries it.
- **A file kept on Modrinth is found without Modrinth's module.** The mirror writes such a file down as a project and a version, so its address is asked for here (`PinnedFiles`).
- **A pack can be repaired**, since the mirror publishes the files of every build.
- **Its registry of mods is a project source that is not searched.** It is asked whose a jar is, by the sha1, which is the id its projects go by. Nothing is installed from it.
