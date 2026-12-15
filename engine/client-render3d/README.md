# client-render3d

A Minecraft player in 3D for Compose: the skin, the cape, poses and turning it by hand.

## Using it

```kotlin
dependencies {
    implementation(project(":engine:client-render3d"))
}
```

```kotlin
val state = rememberSkinViewState(initialAnimation = Cycles.idle())

SkinView3D(
    skin = picture,
    rim = MaterialTheme.colorScheme.primary,
    moves = true,
    modifier = Modifier.fillMaxSize(),
    autoSpin = false,
    zoomable = true,
    state = state,
)

Button(onClick = { state.play(Poses.Sit.asSource()) }) { Text("Sit") }
```

| Parameter                 | What it is for                                                                          |
|---------------------------|-----------------------------------------------------------------------------------------|
| `skin`, `cape`            | The textures. Narrow arms, the old 64x32 layout and HD sizes are told from the picture. |
| `rim`                     | The colour of the light along the edge turned away. Usually your theme's accent.        |
| `moves`                   | False where the person turned motion off: no spin, and a pose is there at once.         |
| `framing`                 | `Full` for the whole figure, `Bust` for a card.                                         |
| `interactive`, `zoomable` | Turning it by hand, and the wheel with a double click to go back.                       |
| `state`                   | Keeps the angle, the zoom and the pose. Pass your own to drive the figure.              |

## What to know

- **It knows no theme.** The colour, whether it may move and the pointer over it are yours to say. `state.dragging` is true while the figure is being turned, for the pointer.
- **The GPU draws it** on the desktop and from Android 13 on. Below that it goes through the processor, where the picture is plainer: no light along the edge and no shadows.
- **The shadow on the floor is the figure's own**, cast by the light it is lit by, so it reaches to the right of the figure and behind it. It fades out towards the edge of the view. Set `floorShade` to 0 to have none.
- **A figure at rest costs nothing.** With `autoSpin` off and a still pose no frames are asked for. An idle pose breathes, and breathing is thirty frames a second.
- For a 3D scene of your own there is `Scene3DView` in the same module, which is drawn by the processor.
