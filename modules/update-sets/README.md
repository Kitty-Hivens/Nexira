# update-sets

The launcher as a set on disk. A release of one platform is a signed index and the layers it names, the sets live under `<dataDir>/app`, and the pointer `current` says which one runs. Both the [update](../update/README.md) and the installed launcher read them through this, which is why it is a library with no id rather than an API.

## Reading a release

- `SignedIndex.open(index, signature, ReleaseKeys.trusted, ReleasePlatform.current())` answers `Valid` with the `ReleaseIndex`, or `Refused` with the reason. Nothing of an index is parsed before its signature checks.
- `LauncherVersions.compare(a, b)` orders two launcher versions, prerelease tiers included: `preview < alpha < beta < rc < nightly < release` within one base version.
- `ReleasePlatform.of(os, arch)` names a platform the way an index does, `linux-x64`, `windows-arm64`, `macos-arm64`.

## Keeping sets

`SetStore(dataDir.resolve(SetStore.DIR))` holds them.

- `assemble(index, indexBytes, signature, fetch)` makes a set beside the running one. A layer the running set holds unchanged is linked from it, every other is fetched by `fetch` and checked file by file. It resumes after an interruption.
- `switchTo(name)` makes it run from the next start, `rollback()` goes back to the one before, `prune(index)` drops what neither needs.

## Starting the newest set

`SetHandOff(store, installed, trusted, platform)` is what the installed launcher asks first, on the desktop only.

- `decide()` answers `Run(set)` for a set newer than `installed` whose index still checks and that did not fail last time, else `RunHere`. A set that is refused is rolled back once.
- `start(set, args, wrapper)` runs it with the JVM options its `launch.args` names and waits until it reports its first frame. A set that ends or keeps silent first is given up and the pointer goes back.
- A launcher started this way finds `NEXIRA_SET` in its environment and must not hand over again.

`WholeFileUpdateLeftovers.tidy(dataDir)` ends what a launcher from before the sets left behind when it replaced its own AppImage.
