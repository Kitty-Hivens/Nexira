# file-picker-android

Answers `file-picker-api` on a phone with the system's own picker.

## Use

Add `nexira.file.picker.android` to the build. The activity calls `FileKit.init(this)` before anything is picked.

## Things to know

- **A file from a document provider has no path.** `path` is null and `openStream()` reads it.
