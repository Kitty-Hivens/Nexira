# draw-target-api

What a window is drawn on: the GPU, or the processor where the GPU cannot be reached.

## Using it

Most code never does. A window opened through [`mini-app`](../../dev-tools/mini-app/README.md) has its target already. Where you open windows yourself:

```kotlin
val platform = Platform.found            // starts the windowing system, so it comes first
val targets = DrawTargets.found()

when (targets.drawsWith) {               // what the window has to be opened for
    DrawsWith.OpenGL -> WindowSurface.OpenGL
    DrawsWith.Processor -> WindowSurface.None
    DrawsWith.Vulkan -> WindowSurface.Vulkan
    DrawsWith.Metal -> WindowSurface.Metal
}
```

## What to know

- **Ask before opening a window, on the platform's thread.** A window belongs to the kind of surface it was opened for, and no system lets that be changed after.
- **`found()` is a function because the answer depends on the machine.** Each provider says for itself whether it can draw here, and the processor is asked last. The answer is not kept, so hold on to it.
- **`attempt` guards a question that can end the process.** Some drivers take the application down when asked. Pass a file, and the next start finds it and goes another way.
- It throws where nothing can draw.
- **A yes can still be wrong.** The machine is asked before the window exists. Where the window is then refused, `DrawTargets.processor()` is the provider to open it again with. [`app-windows`](../app-windows/README.md) does that by itself.

## What answers it

[`draw-target-gl`](../draw-target-gl) and [`draw-target-software`](../draw-target-software). An assembly brings both as `runtimeOnly`.
