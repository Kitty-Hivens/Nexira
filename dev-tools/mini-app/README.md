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

## With modules behind it

```kotlin
MiniModules(modules = listOf(MyModule), data = AppFiles.found.folder, offered = listOf(Greeter::class)) {
    single { Greeter() }
}.use { modules ->
    miniApp("A bench") { modules.Provide { MyScreen() } }
}
```

`MiniModules` brings compiled modules up with their keys, without a document and without a widget. It stops at the first module whose keys do not fit and names it.

The block declares what your application answers itself, and `offered` says which of that the modules may have. Some modules ask for a good deal: for the wardrobe and the accounts see the whole list in [`wardrobe-bench`](../wardrobe-bench/src/main/kotlin/dev/hivens/bench/wardrobe/Backend.kt).

## What to know

- Call it on the thread the process started on. It returns once the window is closed.
- Run with `--enable-native-access=ALL-UNNAMED` and `-Djava.awt.headless=true`, and on macOS with `-XstartOnFirstThread`.
- It is for benches and is not shipped.
