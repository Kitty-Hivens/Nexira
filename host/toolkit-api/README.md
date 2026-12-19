# toolkit-api

The contract a graphics stack answers to run an interface in a window. It names the window, the drawing target and the platform's events, and no graphics stack, so the stack can be swapped: [`toolkit-compose`](../toolkit-compose/README.md) answers it today.

## Using it

```kotlin
val root: ToolkitRoot = toolkit.open(window, target, content)
root.deliver(event)              // each platform event for this window, in order
root.draw(nanos)                 // a frame the loop decided to draw
root.caret.value                 // where typing is wanted, or null
root.takesPress(x, y)            // whether what is drawn takes a press there
root.close()                     // the target is not closed, whoever made it closes it
```

| Member                   | What it is                                                                             |
|--------------------------|----------------------------------------------------------------------------------------|
| `Toolkit<C>.open`        | runs content of type `C`, in the stack's own language, in a window through a target    |
| `ToolkitRoot.deliver`    | takes one platform event, an event it has no use for is ignored                        |
| `ToolkitRoot.draw`       | draws one frame, called only for the frames the loop draws                             |
| `ToolkitRoot.caret`      | where in the window typing is wanted, for whoever tells the system about input methods |
| `ToolkitRoot.takesPress` | whether something drawn at a point takes a press, since 1.1, false by default          |
| `ToolkitRoot.close`      | lets go of the interface                                                               |

## What to know

- Everything is called on the platform's thread.
- `takesPress` is asked by whatever tells the windowing system where a window's own frame is, possibly at every move of the pointer. A root answers from what it already knows rather than walking its tree, and a root written before 1.1 answers false.
- `C` is a type parameter on purpose. Naming the content type would name a graphics stack in the one contract that exists so the stack can change.
