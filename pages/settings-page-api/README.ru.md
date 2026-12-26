# settings-page-api

Настройки лаунчера для других модулей: `nexira.settings.page` 2.1. Как их открыть и как принести в них свой раздел.

## Как открыть

```kotlin
val show = rememberScopedCommand(PagesKeys.Show)
show?.invoke(Show(SettingsPage.Screen))
```

## Как принести раздел

`SettingsSectionContribution` объявляет то, что можно менять, как `ModuleSetting`, и два ключа уровня приложения из своего модуля: `values`, что выбрано сейчас по ключу настройки, и `change`, который меняет одну из них.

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

Вкомпилированный модуль перечисляет его среди своих `contributions`. Jar перечисляет его в `META-INF/services/dev.hivens.settings.page.api.SettingsSectionContribution`.

## Что важно знать

- **Страница ничего не хранит.** Выбранное принадлежит вашему модулю и лежит в его домене настроек.
- **Пишите через `ModuleValues.encode`, читайте через `ModuleValues`.** Настройка без значения стоит на том, что объявлено по умолчанию.
- **Называйте API в `uses`, а не в `requires`.** Лаунчер без страницы настроек ваш модуль всё равно запустит.
- **Раздел уходит вместе с модулем**, и у модуля, которого нет в сборке, раздела нет.
- **`rank` упорядочивает разделы модулей** между собой. Категории самой страницы стоят вокруг них.
