# source-mirror

The Hivens mirror as a source of the [catalogue](../catalogue-api/README.md). Lists its packs, and installs, updates, reattaches and repairs them.

## Putting it into an assembly

Bring `MirrorSourceModule` in beside `CatalogueModule`. It takes `SmrtPackClient`, `PackInstaller`, `PackUpdateService` and `ISettingsService` from the services. `ReadingLanguage` is optional and says which languages a description is wanted in. Without it that is the language of the settings.

## What to know

- **The whole listing comes in one answer**, so `paged` is false, and a query is matched here and not on the server.
- **It has one filter, who built a pack:** the mirror itself or its community. Each card names its option in `facets`.
- **The build installed is the one picked.** The mirror's current build is never put in its place.
- **A pack can be repaired**, since the mirror publishes the files of every build.
