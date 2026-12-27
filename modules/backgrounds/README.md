# backgrounds

What stands behind a composition: the person's own wallpaper, or a background source a module brings. It answers `background-api`.

## Use

Add `nexira.backgrounds` to the build and place its widgets: `backdrop.wallpaper` first, so everything else stands over it, and `backdrop.front` for what a source draws in front.

The settings are read and changed through `background-api`:

```kotlin
val settings = rememberScopedSource(BackgroundKeys.Settings).valueOrNull()
val update = rememberScopedCommand(BackgroundKeys.Update)

Slider(settings?.blurRadius ?: 0f, onChange = { radius -> update?.invoke { it.copy(blurRadius = radius) } })
```

To bring a background of your own, contribute a `BackgroundSource`. It is listed in `BackgroundKeys.Sources` and offered beside the others.

`backgrounds` reads pictures. For what moves, contribute a `WallpaperMedia`, as `backgrounds-skinema` does. For what moves the wallpaper besides the pointer, contribute a `WallpaperSway`.

## Things to know

- **A file is what its bytes say**, not its name. Without a `WallpaperMedia` an animation is its first frame and a video is not drawn.
- **A wallpaper that is not drawn has a reason**, `BackgroundKeys.Trouble`. It is null while the wallpaper is drawn or still opening. A `WallpaperMedia` with nothing to show calls `WallpaperScene.failed`.
- **The copies are in `background-cache`**, which is cleared of everything not in use each time a wallpaper is picked. A picture taller than the tallest screen is scaled down once.

- **A change is a function of what the settings are when it lands**, so change only your own field. Two writers do not undo each other.
- **The settings are `background.json`** in the data directory. A change is live at once, and a burst of them, a slider being dragged, is one write.
- **A value this build does not know is kept**, and written back as it was.
- **The first source of an id wins**, the compiled modules' before a jar's.
