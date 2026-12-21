# window-sdl

SDL3 answering the window contract (`window-api`): opens windows, keeps their state in step with the platform's events, and hands the window manager the regions of a frame a module draws.

## Using it

```kotlin
dependencies {
    runtimeOnly(project(":host:window-sdl"))
}
```

```kotlin
val window = Windows.found.open(WindowSpec(title = "Nexira", surface = WindowSurface.OpenGL))
```

## What to know

- Every call belongs on `Platform.main`. `open` checks it and throws elsewhere.
- `WindowState.allows` reports maximize and minimize as the compositor declares them. On Wayland they are read from `xdg_toplevel.wm_capabilities`, which SDL does not expose: at the first window a surface with an `xdg_toplevel` role and no buffer is made on SDL's own `wl_display` with a separate event queue, read and destroyed. Nothing is shown. A compositor with `xdg_wm_base` below version 5, X11, Windows and macOS report both as allowed.
- The capabilities are read once per process. A compositor that changes them later is not followed.
- Resizing is set through SDL. Moving is always allowed.
