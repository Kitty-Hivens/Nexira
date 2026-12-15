# budget

Says what a launcher costs while nobody touches it, and fails the build where that is more than it may.

## Using it

An assembly names its screens and their limits:

```kotlin
assembly {
    application = "dev.hivens.mottie.MainKt"
    budgets {
        register("browse") {
            arguments = listOf("--open=browse")
            frames = 1.0      // drawn in a second
            processor = 10.0  // hundredths of one core
            memory = 300      // megabytes resident
        }
    }
}
```

```
./gradlew :apps:mottie-desktop:budget
```

The launcher starts as it is laid out, on an empty folder of its own and with no window on your screen. It is left alone for 45 seconds and measured for 30. What was found is printed and stays in `build/budget/<screen>`: `verdict.md`, and `modules.tsv` with the classes and the live objects of every jar.

## What to know

- The limits are for the Linux launch profile. Memory is read from `/proc`, so on another system the check fails rather than passes unseen.
- With no screen the picture is drawn by the processor and no graphics driver is loaded. A real window holds more memory, and what a frame costs the GPU is not seen here.
- About one per cent of a core is the measuring itself: with no screen SDL looks at its queue a thousand times a second instead of sleeping on it.
- A screen where something moves on purpose draws all the time. Give it a limit of its own, or none.
- A limit goes down when the launcher gets cheaper. Raise one only together with the reason in the commit.
- The launcher is not told it is being measured. `boot.conf` names this module as the application, and it calls the real one.
