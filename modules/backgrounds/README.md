# backgrounds

The wallpaper's settings and the background sources modules bring. It draws nothing: the backdrop does, from what this module answers.

## Use

Add `nexira.backgrounds` to the build. The settings are read and changed through `background-api`:

```kotlin
val settings = rememberScopedSource(BackgroundKeys.Settings).valueOrNull()
val update = rememberScopedCommand(BackgroundKeys.Update)

Slider(settings?.blurRadius ?: 0f, onChange = { radius -> update?.invoke { it.copy(blurRadius = radius) } })
```

To bring a background of your own, contribute a `BackgroundSource`. It is listed in `BackgroundKeys.Sources` and offered beside the others.

## Things to know

- **A change is a function of what the settings are when it lands**, so change only your own field. Two writers do not undo each other.
- **The settings are `background.json`** in the data directory. A change is live at once, and a burst of them, a slider being dragged, is one write.
- **A value this build does not know is kept**, and written back as it was.
- **The first source of an id wins**, the compiled modules' before a jar's.
