# file-picker

Answers `file-picker-api` on a desktop with the dialogs the windowing system draws.

## Use

Add `nexira.file.picker.system` to the build, and a provider of `file-dialog-api`, such as `file-dialog-sdl`. Without a provider every request fails, and the page that asked says so.

## Things to know

- **A dialog stands over the window that asked.** The window is `HostSystemKeys.Window` of `system-api`. Without it the dialog can open behind the launcher.
- **The type line shows the extensions.** The words would be this module's in another module's dialog.
