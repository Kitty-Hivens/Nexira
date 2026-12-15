# wardrobe-api

A person's skins and capes: what there is, what is worn, taking a picture in and putting a look on an account.

## Using it

```kotlin
dependencies {
    implementation(project(":modules:wardrobe-api"))
}
```

```kotlin
val wardrobe = rememberScopedSource(WardrobeKeys.Wardrobe).valueOrNull() ?: return
val wear = rememberScopedCommand(WardrobeKeys.Wear)

wardrobe.skins.forEach { look ->
    SkinButton(look.name, File(look.texture), worn = look.id == wardrobe.wornSkin) {
        wear?.invoke(WearLook(look.id))
    }
}
```

| Key        | What it carries                                                                                                                          |
|------------|------------------------------------------------------------------------------------------------------------------------------------------|
| `Wardrobe` | The skins, the capes and the game's own skins, which of them are worn, and whose account is dressed. Null until first read off the disk. |
| `Wearing`  | The latest look asked to be put on and how it goes.                                                                                      |
| `Added`    | The latest picture taken in: the look it became, or why it was refused.                                                                  |
| `Players`  | The skins of players asked about, by name.                                                                                               |

| Command            | What it does                                                                         |
|--------------------|--------------------------------------------------------------------------------------|
| `Wear`             | Puts a look on the account. **This reaches the server**, and nothing else here does. |
| `Add`              | Takes a PNG in. The same pixels as a look already there are that look.               |
| `Rename`, `Remove` | Changes a look of the person's own. `Remove` deletes the file at once, so ask first. |
| `AskPlayer`        | Finds a player's skin by name.                                                       |

## What to know

- **A texture is the path of a PNG.** Read it with whatever your toolkit has. What is at the path never changes while the look keeps its id, so a decoded picture may be kept by that id. A player's skin is the exception, and its `revision` says when it changed.
- **A command answers nothing.** Give it a `ticket` of your own and look for the same one in `Wearing` or `Added`.
- **`account` is null where nobody can be dressed.** The skins are still there to look at, and `Wear` ends in `Failed` with `no-session`.
- **`capeStanding` may be `Unknown`.** Offer the cape then. A refusal costs one press, and a hidden cape leaves somebody entitled to it with nothing to press.

## What answers it

[`wardrobe`](../wardrobe/README.md). A module outside this tree names the API in its manifest as `nexira.wardrobe=1.0`.
