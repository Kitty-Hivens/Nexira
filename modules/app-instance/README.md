# app-instance

One copy of the application on one data folder. A start takes a lock on the folder, a second start gives way and tells the first to come to the front.

## Using it

```kotlin
dependencies {
    implementation(project(":modules:app-instance"))
}
```

```kotlin
if (!SingleInstance.acquire(dataDir)) return       // another copy runs, and it was told to show itself
scope.launch { SingleInstance.onSecondStart(dataDir) { window.show() } }
```

| Member                         | What it does                                                                                                  |
|--------------------------------|---------------------------------------------------------------------------------------------------------------|
| `acquire(dataDir)`             | Takes the lock on `dataDir/.lock`. False where another copy holds it, which is then signalled to show itself. |
| `onSecondStart(dataDir, show)` | Calls `show` each time a later start gave way to this copy. Runs until cancelled.                             |
| `release()`                    | Lets the lock go, for a restart that starts the next copy before this one ends.                               |

## What to know

- **Running is the lock, never the process id.** `dataDir/.lock.pid` names who last held it, and outlives a process that died. `flock -n .lock true` succeeds exactly when nobody holds it.
- **It fails open.** Where the lock cannot be taken for any reason but another copy, the start goes on: two copies are better than none.
- **Desktop only.** A phone's system keeps one task of an app by itself.
