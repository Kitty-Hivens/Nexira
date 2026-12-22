# diagnostics-api

The report of a crash, and the bundle a person sends with a report.

## Using it

```kotlin
dependencies {
    implementation(project(":modules:diagnostics-api"))
}
```

Write a crash down. This needs no services, so it works before there are any:

```kotlin
val reports = CrashReports.found

Thread.setDefaultUncaughtExceptionHandler { thread, thrown ->
    val report = reports?.write(thrown, thread)
}
```

Let a person make a bundle:

```kotlin
val bundle by rememberSource(DiagnosticsKeys.Bundle)
val make = rememberAction(DiagnosticsKeys.MakeBundle)

Button(onClick = make, enabled = !bundle.making)
```

| Key            | What it carries                                                                |
|----------------|--------------------------------------------------------------------------------|
| `Folders`      | Where the logs and the crash reports are.                                      |
| `Bundle`       | Whether one is being made, the last one made, and why the last attempt failed. |
| `MakeBundle`   | Makes one and shows the folder it is in.                                       |
| `ReportBundle` | Copies its path and opens a new issue about it in the browser.                 |

## What to know

- **Read `CrashReports.found` while the process is healthy.** A dying one may not load a class any more.
- **`write` throws where the file cannot be written.** Guard it in a handler, or the handler is called for its own failure.
- **`issueUrl` carries the report in the address.** GitHub has it as the page opens, before Submit. Open it only when the person asks.
- **A bundle belongs to the application and not to a page.** It is finished when the person leaves the page, and coming back finds it.

## What answers it

The [`diagnostics`](../diagnostics/README.md) module. A module outside this tree names the API in its manifest as `nexira.diagnostics=1.0`.
