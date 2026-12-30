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

| Key                | What it carries                                                                                        |
|--------------------|--------------------------------------------------------------------------------------------------------|
| `Library`          | Every pack installed, as `PackView`.                                                                   |
| `Launches`         | Where the launch of each pack stands.                                                                  |
| `Installs`         | Every install, running or finished and not yet dismissed.                                              |
| `Updates`          | What the launcher last learned about a newer build of each pack.                                       |
| `Operations`       | The last thing done to each pack: `PackOperationView`, its kind and where it stands.                   |
| `ReattachPreviews` | What putting a detached pack back on its source would do to its files.                                 |
| `Work`             | What holds each pack now, whoever started it. A free pack is absent.                                   |
| `Sizes`            | What each pack takes on the disk, in bytes, once `MeasurePack` has asked.                              |
| `Abilities`        | What the sources of each pack let be done to it: a repair, a reattach, a detach that can be undone.    |
| `LaunchTargets`    | What the game of each pack can be started into: a server, a world. See `LaunchInto`.                   |
| `FileEndings`      | What the files `ImportPack` takes end in, by the formats the modules bring. Empty where there is none. |
| `Settings`         | What the person chose about packs updating by themselves, `PackUpdateSettings`.                        |

Commands give no answer of their own. What came of one is read from the source the table names.

Three commands add a pack, and all three are followed in `Installs`:

| Command       | What it takes                                                                                |
|---------------|----------------------------------------------------------------------------------------------|
| `InstallPack` | A build of a pack the catalogue lists.                                                       |
| `CreatePack`  | A name, a version of Minecraft and a loader, for a pack with nothing in it.                  |
| `ImportPack`  | A file, as a `PackArchive`. One without a path is copied by the packs module for the import. |

```kotlin
val create = rememberScopedCommand(PackKeys.CreatePack)
val installs = rememberScopedSource(PackKeys.Installs).valueOrNull().orEmpty()

create?.invoke(CreatePackRequest(key, name, gameVersion = "1.20.1", loader = "fabric"))
when (val at = installs[key]?.status) { /* running, succeeded, failed, cancelled */ }
```

A format a pack is kept in as a file is brought by a module, and the packs module names none:

```kotlin
object MyFormat : PackFormatContribution {
    override val id = "my-format"
    override val label = "my.format.name"
    override val endings = listOf("mypack")
    override fun open(services: LevelServices): PackFormat = MyReader(services.get<PackRepository>())
}
```

`PackFormat.holds` tells a file by what is inside, never by its name, and throws `PackArchiveRefused` for a damaged one. `PackFormat.install` makes the pack, puts its record into the store and answers it. A jar lists the contribution in `META-INF/services/dev.hivens.packs.api.PackFormatContribution`.

Three commands start a game, and all three are followed in `Launches`:

| Command       | Where the game goes                                                                                  |
|---------------|------------------------------------------------------------------------------------------------------|
| `LaunchPack`  | To the server of the pack, `InstanceRuntime.server`, with a token to join by. Its menu otherwise.    |
| `LaunchInto`  | To the server or into the world the request names, whatever the pack has of its own.                 |
| `PlayOffline` | Its menu. The game has no token, so it is not sent to a server that would only turn the player away. |

```kotlin
val launchInto = rememberScopedCommand(PackKeys.LaunchInto)
val into = rememberScopedSource(PackKeys.LaunchTargets).valueOrNull()?.get(packId)

if (into?.world == true) launchInto?.invoke(LaunchIntoRequest(packId, LaunchTarget.World("New World")))   // the folder under saves
if (into?.server == true) launchInto?.invoke(LaunchIntoRequest(packId, LaunchTarget.Server(address)))     // as the pack's list has it
```

A server that did not answer or did not let the player in leaves the player in the menu of the game, and the launch is an ordinary one.

The rest act on a pack that is there, and are followed in `Operations`:

| Command                      | What it does to a pack                                                              |
|------------------------------|-------------------------------------------------------------------------------------|
| `UpdatePack`, `SwitchPack`   | Moves it to the latest build or to the one asked for.                               |
| `RollbackPack`               | Puts it back as a snapshot has it.                                                  |
| `RepairPack`                 | Puts right the files that do not match its build.                                   |
| `DetachPack`, `ReattachPack` | Takes it off its source, and puts it back.                                          |
| `CheckPack`                  | Asks its source for another build. The answer is in `Updates`.                      |
| `LookAtBuilds`               | A page that shows a newer build of it is on screen. No notice says there is one.    |
| `DeletePack`                 | Deletes it with its files.                                                          |
| `DismissOperation`           | Forgets how the last of these ended, once it was shown.                             |

`UpdateSettings` changes what `Settings` carries: `update(SettingsChange { it.copy(auto = false) })`.

The work is the app's and one at a time on a pack. What cannot start says so as the outcome: `Refused` names the work that holds the pack, `SourceRefused` the source that is not loaded or cannot do it. `PackOperationLine` in [`pack-ui-kit`](../../pages/pack-ui-kit/README.md) draws an operation in the person's language.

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

## What a source does to its packs

A module that brings a source answers with `SourcePackWork` on what its pack source opens. Every part is optional, and one left null is not offered:

```kotlin
class ShelfPacks(listing: PackListing) : PackListing by listing, SourcePackWork {
    override val installer = SourceInstaller { build, onReserveDir, progress -> install(build, onReserveDir, progress) }
    override suspend fun art(packId: String) = PackArt(iconUrl, bannerUrl)
}
```

| Part                  | What it does                                                                                 |
|-----------------------|----------------------------------------------------------------------------------------------|
| `installer`           | Installs a `SourceBuild` as a new pack and registers it.                                     |
| `updater`             | `PackUpdater`: the builds of a pack, moving between them, and back to a snapshot.            |
| `reattacher`          | `PackReattacher`: measures a detached pack against a build and puts it back on it.           |
| `repairer`            | Measures a pack against the build it is on and puts right what does not match: `PackRepair`. |
| `contents`            | `BuildReader`: what a build contains, file by file, and what it changed since another.       |
| `keepsModsToTheBuild` | Whether `mods/` is held to the build, so a mod a person put there is not kept.               |
| `namesJava`           | Whether every build names the Java it was made for. False: the game version decides it.      |
| `art`                 | The pack's cover, asked again on every start.                                                |

The work is taken from whichever module brought the source, a jar's among them. Another module finds it by a pack's record:

```kotlin
val work = services.find<PackWorks>()?.work(pack.packRef.origin)
```

## What a build contains

`BuildContents` is the files of a build as its source says them, each a `BuildEntry` with its path, its digest and whether the build works without it. A person may switch off a mod of those and nothing else, which is `switchable`: resource and shader packs are selected in the game. The rules are functions over it and name no source:

```kotlin
val build = work?.contents?.read(pack.packRef.id, pack.installedVersion)
val on = build.switches(pack.optionalContent)            // path to on or off, as the person left it
val next = build.switched(on, "mods/rei.jar", on = true) // brings what it requires, turns off what it cannot run beside
build.problems(next)                                     // what is wrong with that, by path
build.toggles(next)                                      // what to keep in the record
build.changesSince(older)                                // what one build changed since another
```

An entry is followed from build to build by its `key`, since a path mostly carries the version.

## What to know

- **A widget reads `PackView`, never `PackInstance`.** The record is the shape kept on disk and changes for its own reasons.
- **`PackInstance.installedVersion` is the build a pack is on**, and `folderIn(dataDir)` is where its files are. Neither is put together by hand from the fields.
- **`SignInNeed` names a provider by its id**, any the build carries. Null on the record is a pack that names nobody, and it is played on a licence of the game.
- **`CreatePack` and `ImportPack` take a key you choose**, and `Installs` answers under it. A key still running is not started again. The work is the app's, so leaving the page does not stop it.
- **`PackView.iconUrl` and `bannerUrl` are the pictures to draw**, and they change when the source answers. Do not write them down: one can be a file of this machine.
- **A null field is one the source does not publish.** `PackBuild.modsCount` null is not known, zero is none.
- **The latest build is `builds.latest()`, not the first of the listing.** A source may point back at an older one (`PackBuild.servedAsLatest`), and that is the one a check offers.
- **A build's channel is the catalogue's word**: `VersionChannel.of(build.versionType, build.versionNumber)` in `catalogue-api`.
- **`UpdateCheck.Available.plan` is null where the source cannot list a build's files** without the build being fetched. That is not an empty plan.

## What answers it

The [`packs`](../packs/README.md) module answers the keys, and offers two services to a module that names this API: `PackUpdater` lists the builds of any pack, whatever its source, and `PackWorks` finds what the source of a pack does to it. `PackRepository.found` is the store the assembly carries, [`pack-store-xodus`](../pack-store-xodus/README.md) in the launcher, and it throws where the assembly brings none. Whatever rewrites the files of a pack marks it in `InstanceWorkRegistry` first, with `claim`, and asks `RunningPackSource` whether its game runs. A module outside this tree names the API in its manifest as `nexira.packs=8.2`.
