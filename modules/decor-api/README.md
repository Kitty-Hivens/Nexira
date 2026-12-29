# decor-api

What a module brings to change how the interface looks: a screen effect, or a field of particles. `decor` draws both.

## Use

Name `nexira.decor` in the manifest and list the class in the service file of its interface.

A **screen effect** is handed the whole interface and draws it in its place:

```kotlin
class Sepia : ScreenEffect {
    override val id = "sepia"
    override val label = "effect.sepia"
    override val settings = listOf(ModuleSetting.Amount("strength", "effect.strength"))

    @Composable
    override fun Apply(state: ScreenEffectState, content: @Composable () -> Unit) {
        Box(Modifier.drawWithContent { drawSepia(state.values.amount("strength")) }) { content() }
    }
}
```

A **particle field** says where mote `i` is at time `t`, and nothing else. It becomes a widget of the module, `<module>.particles.<id>`.

## Things to know

- **An effect is off until the person turns it on**, in the appearance page. Its settings show under its switch.
- **`Apply` calls `content` exactly once.**
- **`reducedMotion` means hold still.** An effect that moves has to stop.
- **`moteAt` runs for every mote on every frame.** Keep it cheap and without state.
