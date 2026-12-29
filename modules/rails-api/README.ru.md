# rails-api

Что нужно виджету, чтобы стоять в рельсе её пунктом, и правая рельса для тех, кто её открывает.

## Использование

Назовите `nexira.rails`. Пункт, который открывает страницу, спрашивает, в его ли разделе человек, и рисуется в оформлении самой рельсы:

```kotlin
val active = rememberRailSection(instance.instanceId, page = "library", shown = shown?.page)
val selection = rememberScopedSource(RailsKeys.Selection).valueOrNull() ?: RailSelection()
NxRailItem(active, onClick = { show(ScreenId("library").section(start, screens)) }, mark = NxRailMark.valueOf(selection.mark.name)) {
    NxRailGlyph(icon, active)
}
```

Чтобы просто открыть экран, модуль не нужен: в документ кладётся `nav.screen` с id экрана.

## Что нужно знать

- **Раздел определяется тем, как человек сюда пришёл.** Это последняя страница истории, которую открывает какой-нибудь пункт, поэтому проект, открытый из каталога, относится к каталогу.
- **`page` это id страницы в истории**, `HistoryEntry.page`. Для страницы без значений он равен id экрана.
- **Вне рельсы `RailsKeys.Selection` не отвечает.** Там берите значения `RailSelection` по умолчанию.
- **`RailsKeys.Right.over`** говорит, что правая рельса лежит поверх содержимого и рядом для неё нет места.
