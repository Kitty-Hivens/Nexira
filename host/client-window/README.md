# client-window

What the launcher asks of its window beyond what [`window-api`](../window-api) answers: the size and place it opens at, and remembering how it was left.

## Opening and remembering

| Member                                | What it is                                                                        |
|---------------------------------------|-----------------------------------------------------------------------------------|
| `openingFrame`                        | the frame a window opens at, from what was saved and the screens there are now    |
| `SavedWindow`                         | how the window was left, kept in `window.json` beside the data                    |
| `WindowSessionRecorder`               | writes `SavedWindow` once the window stops changing, and once more on the way out |
| `initialWindowSize`, `restoredBounds` | the size a window filling the screen is born with, and the frame it goes back to  |
| `Window.keepMinimumSize`              | keeps the smallest size at a design size cut to the screen the window is on       |
| `Window.unminimize`                   | brings the window back out of the desktop's bar                                   |

## What to know

- Geometry here is in the desktop's own units, the space positions and work areas live in. A window's drawn pixels never appear here, and the two differ by the screen's scale on a dense screen.
- A saved frame is used only while the strip at its top is still on some screen, so an unplugged monitor never brings the window back out of reach.
