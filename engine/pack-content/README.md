# pack-content

What an installed pack's folder holds and how the launcher keeps track of it: the two names of a file that can be switched off, the record of what the pack placed, the changes a held file still owes, the scan an update compares with, and the rule for what `mods/` may hold.

## Using it

```kotlin
dependencies {
    implementation(project(":engine:pack-content"))
}
```

```kotlin
val off = OffName.of("mods/a.jar")                 // mods/a.jar.disabled
val placed = PackFileRecord.placedIn(clientDir)    // null: nothing here knows what the pack placed
val current = scanInstanceState(clientDir, paths)  // a switched-off file counts at its own path
val managed = managedRealPaths(baseline, target)   // every path an apply may touch

val pictures = PackPictures.of(clientDir)         // icon.png, README: what the pack carries itself

val roster = ModRoster()
val verdict = roster.enforce(clientDir, baseline, carried)  // before a bound launch: what does not belong is removed
val reading = roster.inspect(clientDir, baseline, carried)  // during a session: the same rule, nothing touched
```

## What to know

- **`OffName` is the only place that knows the name of a switched-off file** and which paths can have one: anything under `mods/`, and a `.zip` directly in `resourcepacks/` or `shaderpacks/`.
- **`ContentRef` carries a file's own name**, never the off one.
- **No record and an empty record are different answers.** `PackFileRecord.placedIn` is null for an instance that carries none, and empty for one whose pack placed nothing.
- **`PackFileRecord.captureAll` is for an install only.** After an update the folder also holds what the player added, so an update records its own paths through `captureOf`.
- **`InstanceState.FILES` are replaced, never written into.** A snapshot holds them by a hardlink.
- **`ResourcePackChoice` keeps what the installed build selects in the game's options.** The file on disk is the player's, since the game rewrites it on every exit. `ofBuild` is null where nothing tells, and empty where the build selects nothing.
- **`ResourcePackChoice.merge` is what an update makes of the game's options, for every source.** The player's selection stays until a build selects other packs than the one before it did, and where nothing was kept of that one it stays. The other lines are the build's for an archive that changed the file and the player's for the mirror, which puts the build's own beside them. No update deletes the file, and no repair writes over it.
- **`OffPacks.putBack` is for what an earlier launcher left behind.** Resource and shader packs are selected in the game and have no switch. One found under its off name gets its own back and leaves the game's selection.
- **`ModRoster` is one rule for every source.** A sync (`prune`), a launch (`enforce`), a session under way (`inspect`) and a reattach (`strays`, `dropStrays`) all judge `mods/` by it. A build is given as `mods/` file name to sha1.
- **It judges what a loader would execute and nothing else.** A mod's own folder, a loader's cache and a config under `mods/` are left alone.
- **A file that will not open is `unreadable`, never foreign and never mismatched.** It is kept, and the instance stays unverified.
- **How a loader unpacks the libraries its mods carry is handed in** as `CarriedLibraries`, which the loader states. It keeps only the copies the pack's own jars hold, byte for byte, and null keeps none.
- **`PendingVariants` is called under the instance's lock.** It keeps the renames a running game refused, and the next launch carries them out through `settleLocked`, which takes the lock itself.
- **`InstanceContentManager` changes a player's files under the instance's lock**, and `ContentFolderWatch` tells a screen the folders changed once they hold still. Whether the pack lets the player touch a file is the caller's to ask.
- **`PackPictures` is what a pack has to show when no source publishes anything for it.** `icon.png` at its root, and the picture its readme opens with, taken from Modrinth's host and no other.
- **The names and formats on disk are fixed.** Installed instances carry them.
