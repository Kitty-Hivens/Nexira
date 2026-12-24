# file-picker-api

Has the person pick files or a folder, and reads what they picked.

## Use

```kotlin
val pick = rememberScopedCommand(FilePickerKeys.Pick)

scope.launch {
    val picked = pickFiles(pick, FileRequest(title = title, extensions = listOf("zip"))).getOrElse { failure ->
        // The dialog did not open. Say so.
        return@launch
    }
    val file = picked.firstOrNull() ?: return@launch
}
```

Name `nexira.file.picker` in what the module uses. `file-picker` answers on a desktop, `file-picker-android` on a phone.

## Things to know

- **An empty list is a cancel, a failure is a dialog that did not open.**
- **`pick` is null where the build opens no dialogs.** Disable the control.
- **A picked file may have no path**, as on a phone. Read it through `openStream()`, or have `PickedCopies` put it on disk.
- **Cancelling the caller ends the wait, not the dialog.** No desktop takes a dialog back.
