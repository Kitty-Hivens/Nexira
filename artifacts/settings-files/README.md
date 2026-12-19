# settings-files

Keeps the settings of the modules: one file per settings domain, in a folder of the application's data. It is what an application answers `SettingsStores` with.

## Using it

```kotlin
dependencies {
    implementation(project(":artifacts:settings-files"))
}
```

```kotlin
single<SettingsStores> {
    SettingsDomainFiles(dataDir.resolve(SettingsDomainFiles.DIRECTORY), LegacySettings.None) { _, save -> scope.launch(disk) { save() } }
}
```

That is all: every module that declares a domain with `keys.settings` has its file from then on. The last argument says where a save runs. Left out, it runs where the change was made.

## Worth knowing

- **Run the saves one after another.** A single writer of your own, or `limitedParallelism(1)`, is enough.
- **A change is seen at once and written behind it.** Changes that arrive while a save waits are written by that one save.
- **A file of a newer build is read and never written** for that session. `readOnly` of the store says so.
- **A file that does not read is left as it is** until the next change, and the module gets its defaults.
- **One process at a time sees a change.** A file is read once, so two launchers over one folder learn of each other's changes at their next start.

## Settings from before the modules

A launcher that kept everything in one file hands it over as `LegacySettings`, and a domain takes its own fields out of it through `SettingsDomain.imported`. With no such file it is `LegacySettings.None`.
