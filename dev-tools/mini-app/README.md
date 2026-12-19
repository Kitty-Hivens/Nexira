# mini-app

The smallest application on our window layer, for trying an interface out: one window with your content in it.

## Using it

```kotlin
dependencies {
    implementation(project(":dev-tools:mini-app"))
}
```

```kotlin
fun main() = miniApp("A bench") { Text("hello") }
```

The window, drawing, the pointer, the clipboard and file dialogs are there already. Do not name their providers in a bench, that is what this is for.

## What to know

- Call it on the thread the process started on. It returns once the window is closed.
- Run with `--enable-native-access=ALL-UNNAMED` and `-Djava.awt.headless=true`, and on macOS with `-XstartOnFirstThread`.
- It is for benches and is not shipped.
