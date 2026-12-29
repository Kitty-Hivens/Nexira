# pack-store-xodus

Keeps the records of installed packs in a [Xodus](https://github.com/JetBrains/xodus) database: the launcher's answer to the packs API's `PackRepository`.

## Using it

Put it on the class path and ask the contract, never this class:

```kotlin
dependencies {
    runtimeOnly(project(":modules:pack-store-xodus"))
}
```

```kotlin
val packs = PackRepository.found
```

`found` makes the store in the application's data folder, which `AppFiles` answers: the database in `db`, one entry per pack, so a change writes one record rather than the whole list.

## What to know

- **A record is held to `PackIdentity` before it is kept.** One that names no pack is refused with `IllegalArgumentException`.
- **A database a newer build wrote is read and never written.** Its records stay as they are, and the launcher is told that a newer build owns them.
- **An old `packs.json` is moved in once**, at the first open, and renamed to `packs.json.migrated`. A file that cannot be read is left for a later start rather than replaced by an empty store.
- **An entry that cannot be read is dropped from the list**, and the rest load.
- **The database is opened at the first use**, and kept open until the process ends. Xodus locks its folder, so a second process on the same data folder waits up to five seconds for it.
- **It opens its database from `artifacts/xodus`**, the configuration every Xodus database of the launcher shares.

## Replacing it

Another store answers `PackRepository` in its own `META-INF/services/dev.hivens.packs.api.PackRepository`. Moving the records a player already has into it is that store's job.
