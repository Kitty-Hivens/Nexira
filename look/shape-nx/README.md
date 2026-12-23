# shape-nx

A provider of the shape axis with corners that are nearly square: 4 dp for a control, a card and a menu, 6 for a sheet, 8 for a dialog.

## Using it

The look manager brings it in where it is chosen for the axis `shape`. A module chooses it by command:

```kotlin
update(SettingsChange { it.withOverride(Shape.id, "nx") })
```

By hand it is the same line in `settings/look.json`:

```json
{ "schema": 1, "value": { "overrides": { "shape": "nx" } } }
```

A pack names it as `Shape.id to "nx"`. A preview or a test takes the same answers from `nxShapeAnswers()`.

## What to know

- **The numbers are here and nowhere else.** A component asks by role (`NxShapes.card`, `NxShapes.control`), so a corner changed in `NxShapes.kt` of this module changes it everywhere.
- **A component writes a corner of its own only where the thing is not a role**, a round button or a mark a few points wide.
- **`NxShapes.mark` of `nx-ui` follows the card**, as a share of the mark's side.
- **[`shape-rounded`](../shape-rounded/README.md) answers the same axis** with softer corners, and is the one the launcher is drawn with by default.
