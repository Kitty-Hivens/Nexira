# pack-ui-kit

What the pages share about a pack: its art, its launch control, its badges and the parts it is staged with.

## Using it

```kotlin
dependencies {
    implementation(project(":pages:pack-ui-kit"))
}
```

```kotlin
val control = rememberLaunchControl(pack, session)   // what Play says and does now, and why not

PackColours(pack.id, pack.bannerUrl, Modifier.fillMaxSize())
BigLaunch(control)
SquareAction(NxIcon.FolderOpen, name, onClick)
PackFacts(lastPlayed, playtime, gameVersion, loader, loaderVersion, packVersion)
PackOperationLine(operation)                         // how far an update, a repair or a delete is and how it ended
```

## What to know

- **`rememberLaunchControl` is the one place that decides whether a pack can be played.** A surface draws what it answers and adds no condition of its own.
- **`installedBuildOf(builds, pack)` finds which of a source's builds a pack is on.** Several may have one number, so the number is not compared by hand.
- **A launch that stands at the sign-in for more than a second can be stopped** by the same control, whether it waits for the person or for a slow provider.
- **`PackFacts` lays out nothing.** It is called inside a row, and a row that ends drops the last facts, which are the least asked.
- **`PackColours` is the banner asked for at a few dozen pixels**, so nothing is blurred on the GPU. The text over it is in `NxMedia`, never in the ink of the page.
- **A part has two sizes**, `StageControl` and `StageControlSmall`, and the page picks one for all of them by its window.
