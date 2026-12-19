# app-files

Answers [`app-files-api`](../app-files-api/README.md) on a desktop, with the place each system has for an application's data.

## Putting it into an assembly

```kotlin
dependencies {
    runtimeOnly(project(":modules:app-files"))
    runtimeOnly(project(":modules:app-information"))
}
```

Nothing names this module in code. Being on the class path is all it takes. It requires `nexira.app.information`, since the folder is named after the application.

## Which folder it answers

The first of these that says something:

1. `<NAME>_DATA_DIR` in the environment.
2. The folder the person chose, kept in `~/.<name>.conf`.
3. The system's own place:

| System  | Folder                                                                    |
|---------|---------------------------------------------------------------------------|
| Windows | `%LOCALAPPDATA%\<Name>`                                                   |
| macOS   | `~/Library/Application Support/<Name>`                                    |
| Linux   | `$XDG_DATA_HOME/<name>`, or `~/.local/share/<name>` where that is not set |

An application of another name therefore keeps apart from this one in all three ways, with nothing to configure.

## On a phone

It is not used there. Android hands an application its folder through a `Context`, which a provider made with no arguments does not have.
