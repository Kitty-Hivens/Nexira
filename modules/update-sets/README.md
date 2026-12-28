# update-sets

The launcher as a set on disk. A release of one platform is a signed index and the layers it names, the sets live under `<dataDir>/app`, and the pointer `current` says which one runs. Both the [update](../update/README.md) and the installed launcher read them through this, which is why it is a library with no id rather than an API.

## Reading a release

- `SignedIndex.open(index, signature, ReleaseKeys.trusted, ReleasePlatform.current())` answers `Valid` with the `ReleaseIndex`, or `Refused` with the reason. Nothing of an index is parsed before its signature checks.
- `LauncherVersions.compare(a, b)` orders two launcher versions, prerelease tiers included: `preview < alpha < beta < rc < nightly < release` within one base version.
- `ReleasePlatform.of(os, arch)` names a platform the way an index does, `linux-x64`, `windows-arm64`, `macos-arm64`.

## Keeping sets

`SetStore(dataDir.resolve(SetStore.DIR))` holds them.

- `assemble(index, indexBytes, signature, fetch)` makes a set beside the running one. A layer the running set holds unchanged is linked from it, every other is fetched by `fetch` and checked file by file. It resumes after an interruption.
- `LayerBlob.held(layer, set)` answers which files of a layer a set has already and where each lies in the layer's archive, so a fetcher asks only for the rest.
- `switchTo(name)` makes it run from the next start, `rollback()` goes back to the one before, `prune(index)` drops what neither needs.

## Starting the newest set

`SetHandOff(store, installed, trusted, platform)` is what the installed launcher asks first, on the desktop only.

- `decide()` answers `Run(set)` for a set newer than `installed` whose index still checks and that has not failed, else `RunHere`. A set that is refused is rolled back once.
- `start(set, args, wrapper)` runs it with the JVM options its `launch.args` names and waits until it reports its first frame. A set that fails or keeps silent first is given up and the pointer goes back. One ended by a signal before it is up is kept, and the wrapper ends too.
- Why a set was given up is kept in it, in `.given-up` beside the mark: the exit code, the wait it did not come up in, what the system answered, or why its index does not check. `SetStore.givenUp(version)` reads it as a `GivenUp`. A set from an installed launcher that keeps only the mark reads as `Unknown`, and an older launcher passes the file by.
- A start nobody saw end, the wrapper gone with the set or a kill nothing can catch, is counted in the set's `.starting` mark. The set is tried once more and given up after the second such start in a row.
- A launcher started this way finds `NEXIRA_SET` in its environment and must not hand over again. It calls `SetHandOff.noteStopsFromOutside()` as it starts, so SIGINT, SIGTERM and SIGHUP before its first frame take the mark back and read as a stop rather than a failure.
- `SetHandOff.answerWhileMoving()`, called right after it, answers for a slow start: from the 75th second of the process on the set says it is up where the JVM loaded a class within the last 20 seconds. Launchers up to 2.5.2 wait 90 seconds and never try again a set they gave up. A start that stands still does not answer.

`WholeFileUpdateLeftovers.tidy(dataDir)` ends what a launcher from before the sets left behind when it replaced its own AppImage. Call it once the launcher has stayed up, and where `start` answered true: the launcher that handed over ends at once, and a marker left beside it would put the old file back.
