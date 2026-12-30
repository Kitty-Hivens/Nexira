# catalogue-api

What can be installed: searching it, narrowing it, the page of one project or pack, and asking for an install. It is also what a source of packs is written against.

## Using it

```kotlin
dependencies {
    implementation(project(":modules:catalogue-api"))
}
```

The search runs only while somebody shows it, so say that you do:

```kotlin
val results = rememberScopedSource(CatalogueKeys.Results).valueOrNull()
val show = rememberScopedCommand(CatalogueKeys.ShowResults)
val hide = rememberScopedCommand(CatalogueKeys.HideResults)

DisposableEffect(show, hide) {
    show?.invoke("my.browse")
    onDispose { hide?.invoke("my.browse") }
}
```

The keys stand at three levels, and the level says how many of a thing there are.

| Level  | Keys                                   | What they carry                                                                             |
|--------|----------------------------------------|---------------------------------------------------------------------------------------------|
| App    | `Sources`, `Tags`, `Names`             | Where packs come from, what the filters are built from, and what visited pages were called. |
| Window | `Browse`, `Results`                    | What is searched, and what it found. Two windows search on their own.                       |
| Window | `InstallChoice`, `OpenProject`         | The install that asks where, and the project the open page is about.                        |
| Page   | `ProjectPage`, `BuildPage`, `PackPage` | One page each. Null until shown with `ShowProject`, `ShowBuild` or `ShowPack`.              |

| To do this               | Fire                                                                                            |
|--------------------------|-------------------------------------------------------------------------------------------------|
| Change the search        | `SetKind`, `SetOrigin`, `SetQuery`, `SetSort`, `ToggleFilter`, `ExcludeFilter`, `ClearFilters`  |
| Aim it at a pack         | `Aim`, with the pack and, where there is one, the kind to open on                               |
| Read on, or again        | `MoreResults`, `RetryResults`                                                                   |
| Keep the place in a list | `ScrollResults`                                                                                 |
| Make a page open at once | `WarmPack`, `WarmProject` while the pointer rests on its card                                   |
| Install                  | `ChooseInstall` then `InstallInto` or `InstallNewPack`, or `InstallResult` into the target pack |

## Writing a source

Implement `PackSourceContribution` for packs, `ProjectSourceContribution` for mods, resource packs and shaders, and list them among your module's contributions. A jar lists them in `META-INF/services`.

- **The id is for good.** Installed packs are found by it.
- **`packType` decides who searches your packs.** Named, they go through a project search with its filters. Null, they go through your own `PackListing.search`.
- **Set `paged` to false** where one answer is the whole list.
- **Installing a pack is work a source brings** with what it opens, `SourcePackWork` of the packs API, and `SourceView.abilities` says which of it there is.
- **A project is installed from `ProjectListing.builds`.** The file of a build needs an address and a sha1, and `ProjectBuild.content` says what it is in a pack. Without them it is shown and not installed.
- **A question that could not be asked throws.** An empty answer means there is nothing, and a page tells the two apart.
- **`searches` is false** for a source that only describes what it is asked about. It is asked last whose a file is.

## What to know

- **Every label of a source is a key** into the words of the module that brought it, `SourceView.module`. `label` is for a switch, `place` for a sentence: `Hivens` and `The Hivens mirror`.
- **Draw the old results until the new ones are there.** Clearing the page at every letter makes it flash.
- **Filters a source does not have are not in `Browse`.** Draw what the view offers and nothing by name.
- **A build's channel is `VersionChannel.of(build.versionType, build.versionNumber)`.** A build with no channel, or one this build does not know, reads as the channel its number implies.
- **Which build is an update is `UpdateChannel`'s to say.** It widens from releases to betas to alphas and stops at the first that has any. `effectiveChannel` starts it at the channel of what is installed. Dates are compared with `comparePublished`, never as text.

## What answers it

[`catalogue`](../catalogue/README.md), over [`source-mirror`](../source-mirror/README.md) and [`source-modrinth`](../source-modrinth/README.md). A module outside this tree names the API in its manifest as `nexira.catalogue=7.1`.
