# main-dispatcher

Makes `Dispatchers.Main` of kotlinx run on `Platform.main`, the thread the interface is drawn on.

## Using it

```kotlin
dependencies {
    runtimeOnly(project(":host:main-dispatcher"))
}
```

Nothing to call. `withContext(Dispatchers.Main) { }` and `Dispatchers.Main.immediate` then run on the platform's thread.

## What to know

- An assembly brings it once, beside its platform provider. Without it `Dispatchers.Main` on the desktop is whatever kotlinx finds: with `kotlinx-coroutines-swing` on the class path that is the AWT event thread, with nothing it fails at the first use.
- `Platform.found` is read at the first dispatch, not when kotlinx creates the dispatcher, since the first read starts the windowing system and belongs on the process's main thread.
- Its load priority is above `kotlinx-coroutines-swing` and JavaFX, so it wins where either is still present.
- Desktop only. On Android `Dispatchers.Main` is the main looper of `kotlinx-coroutines-android`.
