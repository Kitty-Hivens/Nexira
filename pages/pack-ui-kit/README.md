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

PackColours(coverSeed(pack), pack.bannerUrl, Modifier.fillMaxSize())
NameCover(coverSeed(pack), pack.name, height)        // the cover of a pack with no picture
BigLaunch(control)
SquareAction(NxIcon.FolderOpen, name, onClick)
PackFacts(lastPlayed, playtime, gameVersion, loader, loaderVersion, packVersion)
BuildsOnScreen(pack.id)                              // on a page that shows the newer build, which is not announced meanwhile
PackOperationLine(operation)                         // how far an update, a repair or a delete is and how it ended
```

## What to know

- **`rememberLaunchControl` is the one place that decides whether a pack can be played.** A surface draws what it answers and adds no condition of its own.
- **With nobody signed in the control names the provider the pack is played with** and opens the sign-in with that one.
- **`installedBuildOf(builds, pack)` finds which of a source's builds a pack is on.** Several may have one number, so the number is not compared by hand.
- **A launch that stands at the sign-in for more than a second can be stopped** by the same control, whether it waits for the person or for a slow provider.
- **`PackFacts` lays out nothing.** It is called inside a row, and a row that ends drops the last facts, which are the least asked.
- **`PackColours` is the banner asked for at a few dozen pixels**, so nothing is blurred on the GPU. The text over it is in `NxMedia`, never in the ink of the page.
- **The colours of a pack go by `coverSeed`**, its id at its source, so the catalogue, the home and its own page draw one pack in one pair of colours, before it is installed and after. `CoverGround` is those colours alone, for a page that writes the name over them itself.
- **A part has two sizes**, `StageControl` and `StageControlSmall`, and the page picks one for all of them by its window.
- **`RamSelector` is memory as a pack's page and the settings both set it**, automatic, an amount, or as in the launcher where the page offers that. Given the JVM arguments, it says itself when a heap typed there wins.
