# app-files-api

Where the application keeps its files on the system it runs on: the folder, and moving it to another one.

## Using it

```kotlin
dependencies {
    implementation(project(":modules:app-files-api"))
}
```

```kotlin
val skins = AppFiles.found.folder.resolve("skins")
```

The contract finds its provider itself. There is nothing to create, to register or to be handed.

| Member           | What it does                                                                                              |
|------------------|-----------------------------------------------------------------------------------------------------------|
| `folder`         | The folder. It may not exist yet, so whoever writes into it makes the folders it needs.                   |
| `moveTo(target)` | Asks for everything to be moved to `target` at the next start. Answers whether the wish was written down. |
| `finishMove()`   | Makes the move asked for. It belongs to whoever starts the application, before any file is opened.        |

## What to know

- **Ask each time, do not keep `folder` in a field.** A move is made while the application starts, and the folder is another one after it. What was kept from before writes into the old place.
- **What lies in the folder is yours to name.** This module knows no `skins`, `logs` or `libraries`. Take a name of your own below `folder`, and do not read another module's.
- **Without a provider it throws**, and the message says so. An assembly that keeps files has to say where.

## What answers it

[`app-files`](../app-files/README.md) on a desktop. On a phone the application answers itself with the folder the system gives it, which cannot be moved. A module of yours answers instead by implementing `AppFiles` and naming the class in `META-INF/services/dev.hivens.app.files.api.AppFiles`.

A module outside this tree names the API in its manifest as `nexira.app.files=1.0`.
