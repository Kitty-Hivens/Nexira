# pack-scan

What is installed in a pack's folder, read from the archives themselves: a mod's name, version, icon and loaders, what it provides and requires, and which of its requirements nothing installed meets.

## Using it

```kotlin
dependencies {
    implementation(project(":engine:pack-scan"))
}
```

```kotlin
val cache = ContentScanCache({ caches.environment() }, "content-scan", json)
val scanner = InstanceContentScanner(cache)

val items = scanner.scan(instanceDir)              // mods, resource packs and shader packs
val one = scanner.read(file, ContentKind.Mod)      // one archive, the same answer
val missing = dependencyIssues(items, loader.manifests, loader.satisfies)  // by the mod that needs it
```

## What to know

- **No source is asked.** Everything comes out of the archives, so a pack of any source, or of none, reads the same way.
- **An archive that cannot be read is skipped**, and `scanReport` names it. A question about the whole folder has no certain answer while there is one.
- **A jar for several loaders names all of them.** Its requirements are kept apart by loader, and `dependencyIssues` counts those of the manifest the pack's loader reads. Which it reads and which ids it answers itself is the loader's to state (`LoaderMods` of `launch-api`), and the caller hands both over.
- **`dependencyIssues` says nothing where it is not certain.** A version it cannot read or a range in an unknown shape is no issue.
- **The cache is optional** and a database that would not open is a miss. An entry is good while the file's size and modification time hold.
- **A change to what is parsed needs `ContentScanCache.FORMAT` moved**, or files that did not change on disk keep their old answer.
- **Icons are fitted into 128 pixels** through the raster codec of the assembly, and kept as they are where there is none.
