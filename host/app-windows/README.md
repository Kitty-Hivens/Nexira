# app-windows

An application made of windows: each one running an interface, all of them driven by the one pump, until the last closes or something asks to quit.

## Using it

```kotlin
val app = AppWindows(platform, windows, targets, ComposeToolkit(platform), typing)
val ended = app.run {
    open(WindowSpec(title = "Nexira"), ComposeUi { Shell() })
}
```

| Member                 | What it is                                                                                                   |
|------------------------|--------------------------------------------------------------------------------------------------------------|
| `AppWindows.run`       | runs the loop on the calling thread and returns how it ended                                                 |
| `AppWindows.open`      | opens a window and runs content in it, with hooks for a close request and a crash                            |
| `AppWindows.quit`      | closes every window and ends the loop, from any thread                                                       |
| `AppWindows.drawsWith` | what a window opened now is drawn with, since 1.2                                                            |
| `AppWindow.window`     | the window, for everything a window answers                                                                  |
| `AppWindow.takesPress` | whether the interface in the window takes a press at a point, asked of whichever one is there now, since 1.1 |
| `AppWindow.reopen`     | puts a fresh interface in the window without taking the window down                                          |
| `AppWindow.close`      | closes the window, the last one ends the loop                                                                |
| `Ended`                | `LastWindowClosed` or `Quit`                                                                                 |

## What to know

- Windows are opened from inside the block `run` takes, on the platform's thread, because opening one is a call into the windowing system.
- `WindowSpec.surface` is filled in by `open`, from what `targets` draws with.
- A window the system refuses with the GPU is opened once more for the processor, which then draws every later window. Those already open keep what they have. The log says so, with the reason. A second refusal is thrown out of `open`.
- An interface that throws is let go of and the window kept, so `onCrash` can `reopen` it and the person never sees the window go. A handler that does neither leaves the window to be closed.
- A window put away or minimised keeps its interface and only stops drawing.
