# rails-api

What a widget needs to stand in a rail as one of its entries, and the right rail for whatever opens it.

## Use

Name `nexira.rails`. An entry that opens a page asks whether the person is in its section, and draws itself with the rail's own look:

```kotlin
val active = rememberRailSection(instance.instanceId, page = "library", shown = shown?.page)
val selection = rememberScopedSource(RailsKeys.Selection).valueOrNull() ?: RailSelection()
NxRailItem(active, onClick = { show(ScreenId("library").section(start, screens)) }, mark = NxRailMark.valueOf(selection.mark.name)) {
    NxRailGlyph(icon, active)
}
```

An entry that only opens a screen needs no module at all: the document holds a `nav.screen` with the screen's id.

## Things to know

- **The section is the way the person went.** Of the pages in the history the last one an entry opens is the section, so a project opened from the catalogue is in the catalogue.
- **`page` is the id a page goes under in the history**, `HistoryEntry.page`. For a page opened with no values it is the screen's id.
- **`RailsKeys.Selection` is absent outside a rail.** Draw with the defaults of `RailSelection` there.
- **`RailsKeys.Right.over`** says that the right rail lies over the content, and that there is no room beside it.
