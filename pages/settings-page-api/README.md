# settings-page-api

The launcher's settings for other modules: `nexira.settings.page` 2.1. Opening them, and bringing a section of your own to them.

## Opening them

```kotlin
val show = rememberScopedCommand(PagesKeys.Show)
show?.invoke(Show(SettingsPage.Screen))
```

## Bringing a section

A `SettingsSectionContribution` declares what can be adjusted as `ModuleSetting`s, and two app keys of its module: `values`, what is set now by the key of the setting, and `change`, which sets one.

```kotlin
object ClockSection : SettingsSectionContribution {
    override val id = "clock.section"
    override val label = "clock.name"
    override val icon = "schedule"
    override val settings = listOf(ModuleSetting.Toggle("seconds", "clock.seconds", hint = "clock.seconds.hint"))
    override val values = SourceKey<Map<String, String>>("clock.values")
    override val change = CommandKey<SettingValue>("clock.set")
}
```

A module compiled in lists it among its `contributions`. A jar lists it in `META-INF/services/dev.hivens.settings.page.api.SettingsSectionContribution`.

## What to know

- **The page keeps nothing.** What is set is your module's, in a settings domain of its own.
- **Encode with `ModuleValues.encode` and read with `ModuleValues`.** A setting with no value stands at the default it declares.
- **Name the API in `uses` and not in `requires`.** A launcher with no settings page still runs your module.
- **A section goes with its module**, and one of a module that is not in the build is not there.
- **`rank` orders the sections modules bring** among themselves. The page's own categories stand around them.
