# shape-rounded

A provider of the shape axis with soft corners: 8 dp for a control, 12 for a card, a menu and a plate, 16 for a sheet, 24 for a dialog. They are the corners the launcher had before [`shape-nx`](../shape-nx/README.md) became nearly square.

## Using it

The look manager brings it in where it is chosen for the axis `shape`. A module chooses it by command:

```kotlin
update(SettingsChange { it.withOverride(Shape.id, "rounded") })
```

By hand it is the same line in `settings/look.json`:

```json
{ "schema": 1, "value": { "overrides": { "shape": "rounded" } } }
```

A pack names it as `Shape.id to "rounded"`. A preview or a test takes the answers from `roundedShapeAnswers()`.

## What to know

- **It stands on no other provider**, so `shape-nx` can change or go without touching it.
- **What a component rounds by a number of its own does not follow it**, and that is a fault of the component where the thing has a role.
