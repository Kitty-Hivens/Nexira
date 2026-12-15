<p align="center"><img src="mottie.svg" width="260" alt="Mottie, a mochi with a face and a flower"></p>

# Mottie

*Like mochi, only with a funnier name.*

A launcher of its own, made of the same modules as Nexira and drawn in Material 3 Expressive. Soft on the outside, with the filling inside.

**There is nothing to start here yet.** The look is being tried out in [`wardrobe-bench`](../../dev-tools/wardrobe-bench), and this folder will hold the application put together from it:

```
./gradlew :dev-tools:wardrobe-bench:run
```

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
