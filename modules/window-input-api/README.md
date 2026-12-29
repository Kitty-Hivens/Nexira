# window-input-api

What a person does in a window that nothing drawn in it took, and where the pointer is over it.

## Using it

Name `nexira.window.input` in what the module uses. The host answers it at the window's level.

```kotlin
val input = rememberScopedSource(WindowInputKeys.Untaken).valueOrNull()
DisposableEffect(input) {
    val taken = input?.take { event -> event is InputEvent.Key && event.name == "f9" && !event.down }
    onDispose { taken?.close() }
}
```

`WindowInputKeys.Pointer` is the pointer's place in dp, over everything the window draws.

## Things to know

- **A focused field keeps its keys.** An event arrives only once nothing focused, nothing under the pointer and no open menu or dialog took it.
- **The last taker is asked first**, and the first one that answers true ends it. Close the handle, or the taker stays.
- **`modal` is true while a dialog holds the window.** Leave the event alone then, unless it acts on the dialog itself.
- **A finger has a right click too.** Held on something that takes no press, it comes as `secondary`, so what a menu hangs on needs nothing for a phone.
- **What is held down right now** is another question, and `input-api` answers it.
