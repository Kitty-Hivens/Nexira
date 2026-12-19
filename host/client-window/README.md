# client-window

What the launcher asks of its window beyond what [`window-api`](../window-api) answers: where its own frame is, the size and place it opens at, and remembering how it was left.

## The window's own frame

A window that draws its own title bar says where the bar is, and the window manager carries the move and the resize out itself.

```kotlin
val regions = FrameRegions()
window.useFrameRegions(regions, grip = 6, takesPress = appWindow::takesPress)
regions.put(key, FrameRegions.Area(left, top, right, bottom), exclusion = false)  // the bar
regions.put(key, null, exclusion = false)                                         // gone
```

| Member                   | What it is                                                                                      |
|--------------------------|-------------------------------------------------------------------------------------------------|
| `FrameRegions.put`       | a place the window is dragged by, or with `exclusion` a place inside one that keeps its presses |
| `FrameRegions.at`        | what is at a point: an edge, a corner, the bar or content                                       |
| `Window.useFrameRegions` | hands the window's hit test to `FrameRegions`, read at the moment the system asks               |

A point of the bar is dragged by only where the interface does not take the press, which `takesPress` answers, so anything drawn over the bar by another layer or module keeps its presses without registering anything. Edges and corners answer only while the window can be resized and is not filling the screen.

## Opening and remembering

| Member                                       | What it is                                                                        |
|----------------------------------------------|-----------------------------------------------------------------------------------|
| `openingFrame`                               | the frame a window opens at, from what was saved and the screens there are now    |
| `SavedWindow`                                | how the window was left, kept in `window.json` beside the data                    |
| `WindowSessionRecorder`                      | writes `SavedWindow` once the window stops changing, and once more on the way out |
| `initialWindowSize`, `restoredBounds`        | the size a window filling the screen is born with, and the frame it goes back to  |
| `Window.keepMinimumSize`                     | keeps the smallest size at a design size cut to the screen the window is on       |
| `Window.toggleMaximize`, `Window.unminimize` | the two questions the launcher asks in its own words                              |

## What to know

- Geometry here is in the desktop's own units, the space positions and work areas live in. A window's drawn pixels never appear here, and the two differ by the screen's scale on a dense screen. `FrameRegions` is the exception: it works in the window's own pixels, which is what a hit test is asked in.
- A saved frame is used only while the strip at its top is still on some screen, so an unplugged monitor never brings the window back out of reach.
