# Mottie

<p align="center"><img src="mottie.svg" width="260" alt="Mottie, a mochi with a face and a flower"></p>

*Like mochi, only with a funnier name.*

A launcher of its own, made of the same modules as Nexira and drawn in Material 3 Expressive. Soft on the outside, with the filling inside.

The interface is this module, and [`apps/mottie-desktop`](../../apps/mottie-desktop/build.gradle.kts) puts the launcher together from it:

```
./gradlew :apps:mottie-desktop:run
```

From source a panel that draws icons by desktop entries has none for Mottie. `./gradlew :apps:mottie-desktop:installEntry` puts one into your menu, in `~/.local/share`, started from this source tree.

It works on the launcher's own data: the skins and the accounts are real, and "Put on" reaches the server. `NEXIRA_DATA_DIR` names another folder to try things on. The catalogue lists the Hivens mirror and Modrinth, and installs nothing yet.

Signing in is in the card under the face in the corner: SmartyCraft with a name, a password and the second factor, and Microsoft with a code typed on its own page. Microsoft goes out under the launcher's own client id, which Microsoft has not approved for Minecraft yet, so its last step is refused. `{"clientId": "..."}` in `msa-config.json` of the data folder, or `NEXIRA_MSA_CLIENT_ID`, puts another in its place, and a blank one takes Microsoft away. The start signs the stored account in, as Andromeda's does, and on SmartyCraft a sign-in ends the session before it: two launchers on one folder take it from each other.

## Settings

At the bottom of the rail, by section: the look, the game, the behaviour, the storage and the Javas. They are kept in `mottie.json` of the data folder, except for the game. That section holds the memory, the window and the JVM arguments every pack is launched with where it sets none of its own. The launch module keeps it in `settings/launch.json`, which Andromeda reads too, and the value of one pack is set on its page. The Javas are listed by their major with the versions of the game each is for, and may be brought ahead of time or taken off the disk. There is no one Java for every pack: a loader is written against a major.

## What sets it apart

| Interface  | What it is                                                                                                   |
|------------|--------------------------------------------------------------------------------------------------------------|
| Andromeda  | Far space, and nobody has seen all of it. Put together from widgets, and a person may rearrange any of it. |
| Pixelaria  | Pixels.                                                                                                      |
| **Mottie** | One piece. Its shapes stretch and spring back, and its layout is its own.                                   |

It shares the modules with the others and none of their drawing: no widgets and none of the `nx` components.

## The logo

Every part of it is a shape out of `MaterialShapes`, only scaled and turned, so Mottie is made of what the interface is made of.

| Part         | Shape                                    |
|--------------|------------------------------------------|
| The mochi    | `SemiCircle`                             |
| Behind it    | `Cookie9Sided`                           |
| The cheeks   | `Puffy`                                  |
| The flower   | `Flower`, with `Sunny` in the middle     |
| The smile    | `SemiCircle`, upside down                |
| The crumbs   | `PuffyDiamond`, `Sunny` and `Clover4Leaf` |

It blinks and squishes now and then, and keeps still where the system asks for less motion.

`mottie.svg` is for the application's icon and anywhere it is large. Under 32 pixels, in a tray above all, take `mottie-small.svg`: the backdrop, the cheeks and the crumbs are gone, the eyes and the flower are larger, and the outline holds on a light panel and on a dark one.
