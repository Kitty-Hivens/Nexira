# system-api

The system the launcher runs on, as a module reads it: what the host can do for the launcher, the machine's facts, and the main screen.

## Using it

```kotlin
dependencies {
    implementation(project(":modules:system-api"))
}
```

```kotlin
val actions = rememberScopedSource(HostSystemKeys.Actions).valueOrNull() ?: NoHostActions
if (actions.restartSupported) actions.restart()
```

| Key                      | What it is                                                                                                   |
|--------------------------|--------------------------------------------------------------------------------------------------------------|
| `HostSystemKeys.Actions` | `HostActions`: a menu entry, moving the data, restarting as it is or into recovery.                          |
| `HostSystemKeys.Facts`   | `MachineFacts`: the system, the runtime, the processor and the memory, read once a run.                      |
| `HostSystemKeys.Screen`  | `ScreenFacts`: the main screen, which only the host that talks to the windowing system knows.                |
| `HostSystemKeys.Screens` | Every screen, the main one first. Empty where the host reports nothing.                                      |
| `HostSystemKeys.Window`  | `Window?` at window level: the window a widget is drawn in, as [`window-api`](../../host/window-api) has it. |
| `SystemKeys`             | Commands: open a web address, a folder or a file, and copy text. One the system cannot do is not answered.   |

## What to know

- **Every action has a flag, and every flag defaults to no.** A screen draws a control only where its flag is set, so a host that offers nothing gets nothing offered: a phone has no menu entry and no restart. `menuEntryInstalled` is an answer read off the disk and no flag.
- **Paths are text**, as the platform writes them, so the contract carries no file type of its own.

A module outside this tree names the API in its manifest as `nexira.system=3.0`.
