# packs-api

Installed packs: the library, launching one, installing, updating, repairing, reattaching and deleting. It has two parts, and a module needs only the one it is for.

- **The keys**, in `PackKeys`, with the plain values they carry. A widget reads `PackView` and fires commands. No Compose and no launcher type.
- **The record, its store and the update values**: `PackInstance`, `PackRepository` where the records are kept, and what a move between builds is told in. A module that brings a source works on these.

## Using it

```kotlin
dependencies {
    implementation(project(":modules:packs-api"))
}
```

Read the library and act on one pack:

```kotlin
val packs = rememberScopedSource(PackKeys.Library).valueOrNull().orEmpty()
val launch = rememberScopedCommand(PackKeys.LaunchPack)

packs.forEach { pack -> PackCard(pack, onPlay = { launch?.invoke(pack.id) }) }
```

| Key                | What it carries                                                             |
|--------------------|-----------------------------------------------------------------------------|
| `Library`          | Every pack installed, as `PackView`.                                        |
| `Launches`         | Where the launch of each pack stands.                                       |
| `Installs`         | Every install, running or finished and not yet dismissed.                   |
| `Updates`          | What the launcher last learned about a newer build of each pack.            |
| `Operations`       | The last update, repair, reattach or delete of each pack, and how it ended. |
| `ReattachPreviews` | What putting a detached pack back on its source would do to its files.      |

Commands give no answer of their own. What came of one is read from the source the table names.

## The update values

What a check, a switch and a rollback answer with, whichever source the pack came from:

| Value                          | What it is                                                                         |
|--------------------------------|------------------------------------------------------------------------------------|
| `PackBuild`                    | One build as its source publishes it. `key` tells two builds with one label apart. |
| `UpdateCheck`, `UpdateOutcome` | Whether a pack can move to another build, and what applying the move did.          |
| `UpdateDirection`              | Newer or older, by the order of the source's own listing.                          |
| `CompatChange`                 | How far a build moves the game and the loader. `classifyCompat` grades it.         |
| `UpdatePlan`                   | Which files a move adds, replaces, removes and leaves beside the player's edit.    |
| `PackSnapshot`                 | A copy of a pack taken before an update, which it can be rolled back to.           |

## What to know

- **A widget reads `PackView`, never `PackInstance`.** The record is the shape kept on disk and changes for its own reasons.
- **`PackInstance.installedVersion` is the build a pack is on**, and `folderIn(dataDir)` is where its files are. Neither is put together by hand from the fields.
- **A null field is one the source does not publish.** `PackBuild.modsCount` null is not known, zero is none.
- **A build's channel is the catalogue's word**: `VersionChannel.of(build.versionType, build.versionNumber)` in `catalogue-api`.
- **`UpdateCheck.Available.plan` is null where the source cannot list a build's files** without the build being fetched. That is not an empty plan.

## What answers it

The `packs` module answers the keys. `PackRepository.found` is the store the assembly carries, [`pack-store-xodus`](../pack-store-xodus/README.md) in the launcher, and it throws where the assembly brings none. A module outside this tree names the API in its manifest as `nexira.packs=7.3`.
