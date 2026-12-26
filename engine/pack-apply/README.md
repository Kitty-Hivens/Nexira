# pack-apply

What every change to an installed pack runs inside: a snapshot to return to, a journal marker that outlives a crash, and the one way back to a snapshot.

## Using it

```kotlin
dependencies {
    implementation(project(":engine:pack-apply"))
}
```

```kotlin
val snapshots = PackSnapshotService(dataDir, json)
val guard = ApplyGuard(snapshots, ApplyJournal(dataDir, json), repository)

DirectoryLock.withLock(clientDir) {
    guard.apply(clientDir, instance, managed, fromVersion, toVersion) {
        // write the files, then the new build onto the record
    }
}
```

`managed` is every path the change may create, replace or remove. The files an instance keeps about itself, `InstanceState.FILES` of `pack-content`, are added to it.

## What to know

- **The caller holds the instance's lock** for `ApplyGuard.apply` and `PackRollback.putBack`.
- **The commit belongs inside the rewrite.** The marker is cleared once the rewrite returns, so a crash before the record is written is rolled back at the next start, and one after it finds nothing to undo.
- **A failed or cancelled apply is rolled back** to the snapshot before the failure goes on. A rollback that fails keeps the marker, and the next starts try again, three in all.
- **A rollback writes the build, not the whole record.** `withBuildOf` takes the version, the manifests and the server binding from the snapshot. Playtime, notes, the name and runtime settings stay as the record has them. A snapshot a reattach took puts back where the pack came from as well.
- **A restore a person asked for** is `PackRollback.putBack` with `chosen`: worlds that stand are left as they are, and a file the player had before a later build shipped its like comes back from the snapshot that holds it.
- **Snapshots hardlink archives** where the filesystem allows and copy the rest, since the game writes its options and configs in place. An archive the apply changes has to be replaced (a new inode), never written in place.
- **Nothing here knows a source.** Which files a build placed is the caller's to say.
