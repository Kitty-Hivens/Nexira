# activity-api

What the launcher is doing, telling of a module's own work, and what the view on screen has selected.

## Using it

```kotlin
dependencies {
    implementation(project(":modules:activity-api"))
}
```

Read the list and act on it:

```kotlin
val activities by rememberSource(ActivityKeys.Feed)
val perform = rememberCommand(ActivityKeys.Perform)

activities.forEach { Row(it, onCancel = { perform(ActivityRequest(it.key, ActivityAction.Cancel)) }) }
```

Tell of your own work: declare an app source holding the list of it, and contribute an `ActivitySource` that names it.

```kotlin
object BackupActivities : ActivitySource {
    override val id = "backup.activities"
    override val label = "backup.name"
    override val key = SourceKey<List<ActivityReport>>("backup.activities")
}

ActivityReport(
    key = world.id,
    kind = ActivityKind.Other,
    title = world.name,
    phase = ActivityPhase.Running(done, total),
    actions = mapOf(ActivityAction.Cancel to ActivityCall("backup.cancel", world.id)),
)
```

| Key              | Level  | What it carries                                                     |
|------------------|--------|---------------------------------------------------------------------|
| `Feed`           | app    | The work of every module, running and just ended.                   |
| `Perform`        | app    | An action an entry of the feed offers.                              |
| `Selection`      | window | What the view shown has selected. Published by the view.            |
| `ActOnSelection` | window | An action on the selection. Answered by the view that published it. |

## What to know

- **A source lists what is, whole**, each time anything changes. Work it listed as running and lists no more is over.
- **A source may go on listing what ended.** An end already seen, or dismissed, is not shown again.
- **`lasting = false`** is for an end that stops being true once it is no longer listed, a check that failed earlier and passes now. Every other failure stays until a person dismisses it.
- **An action is the id of an app command that takes a string, and the string.** It is run through the command registry.
- **`title` is a name and not a sentence**, and is not redacted. `detail` and a failure's `reason` are machine text and are.
- **Publish a selection with `PublishSource` and `PublishCommand`** from the view itself, so both go when it does.

## What answers it

The [`activity`](../activity/README.md) module. A module outside this tree names the API in its manifest as `nexira.activity=3.0`.
