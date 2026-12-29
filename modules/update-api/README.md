# update-api

The launcher's own update as any module reads it: where it is, the version being made, the line it comes over, and what the person chose about it. No Compose and no launcher type, so any visual draws it however it likes.

## Using it

```kotlin
dependencies {
    implementation(project(":modules:update-api"))
}
```

```kotlin
val view = rememberScopedSource(UpdateKeys.State).valueOrNull() ?: return
val settings = rememberScopedSource(UpdateKeys.Settings).valueOrNull()
val change = rememberScopedCommand(UpdateKeys.UpdateSettings)
change?.invoke(SettingsChange { it.copy(mode = LauncherUpdateMode.Ask) })
```

| Key                         | What it is                                                                                             |
|-----------------------------|--------------------------------------------------------------------------------------------------------|
| `UpdateKeys.State`          | The update as it is now, an `UpdateView`. `UpdatePhase.Unavailable` says why this launcher takes none. |
| `UpdateKeys.Check`          | Asks now instead of at the planned time, and tries a failed update again at once.                      |
| `UpdateKeys.Fetch`          | Fetches the update that is `Available` until it is made, and makes a `RolledBack` one ready once more. |
| `UpdateKeys.Restart`        | Starts the launcher again on the set that is `Ready`. Does nothing in any other phase.                 |
| `UpdateKeys.ShowDetails`    | Asks whatever draws the update to show its details. `DetailsAsked` counts the asks.                    |
| `UpdateKeys.Settings`       | What the person chose, a `LauncherUpdateSettings`: the mode, the channel, nightlies, the floor.        |
| `UpdateKeys.UpdateSettings` | Changes what the person chose.                                                                         |
| `UpdateKeys.Origin`         | Which launcher runs, the installed one or a set an update made, a `LauncherOrigin`. Since 3.1.         |

## What to know

- **Everything is at the app level**, one update for the launcher, whichever window asks.
- **An update that did not start is `UpdatePhase.RolledBack`**, with the reason in the person's language, until there is another version. Do not offer it.
- **A newer version that is not built for this computer is `UpdatePhase.NotBuiltHere`**, with that version as the `target`. Say so and offer nothing. Since 4.0.
- **`ReleaseChannel.classify(version)` reads a version's channel** from its suffix, and a `git describe` that is not on a tag is `Dev`, a build from source.
- **A missing key is an answer.** A launcher brought together without the update module has none of these, and whatever draws them draws nothing.

## What answers it

[`update`](../update/README.md). A module outside this tree names the API in its manifest as `nexira.update=4.0`.
