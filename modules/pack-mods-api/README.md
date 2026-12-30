# pack-mods-api

What stands in a pack beside its build, the mods, the resource packs and the shaders: which packs a project could go into, and putting it there with what it cannot run without.

## Using it

```kotlin
dependencies {
    implementation(project(":modules:pack-mods-api"))
}
```

Name `nexira.pack.mods` among what your module uses, and ask for the service where it is there:

```kotlin
val installs = services.find<PackInstalls>() ?: return

val target = installs.targetOf(packId) ?: return
val build = installs.newest(target, builds.of(projectId)) ?: return
val outcome = installs.install(target, builds, build)
```

`builds` is `ProjectListing.builds` of the source that found the project. Everything the install brings comes from that source.

| To find out                             | Ask                                            |
|-----------------------------------------|------------------------------------------------|
| What a pack runs, and what it takes     | `targetOf`, then `PackTarget.runs` and `kinds` |
| Which build would go in                 | `newest`                                       |
| What of a source the pack already has   | `present`                                      |
| Whether anything in its folders changed | `stampOf`, compared with the one before        |
| Where a project could go at all         | `candidates`, every pack with its answer       |

## The mods a build leaves to the person

`OptionalChoices.choose` keeps the choice on the pack's record and switches the files. Give it the whole choice every time:

```kotlin
val next = contents.switched(switches, entry.path, on = true)
val written = choices.choose(pack, contents, contents.toggles(next))
if (!written.await()) showThatItWentBack()
```

It goes on when the screen that asked is gone.

## What to know

- **`landed` is about the build you asked for.** `missing` names the dependencies that did not come with it, and the game refuses the mod until they are there. Show it.
- **A refusal is not a failure.** `InstallProblem.Refused` means the game runs or other work holds the pack. A retry works later and not now.
- **`present` tells the source the digests of the pack's files.** `candidates` tells nobody anything.
- **A target is the pack as it was read.** Read it again after an update of the pack.

## What answers it

[`pack-mods`](../pack-mods/README.md). A module outside this tree names the API in its manifest as `nexira.pack.mods=1.0`.
