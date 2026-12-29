# shape-rounded

A provider of the shape axis with soft corners: 8 dp for a control, 12 for a card, a menu and a plate, 16 for a sheet, 24 for a dialog. The launcher is drawn with them unless another provider is chosen.

## Using it

The default pack names it, so nothing has to be done. Another pack names it as `Shape.id to "rounded"`. A preview or a test takes the answers from `roundedShapeAnswers()`.

## What to know

- **It stands on no other provider**, so [`shape-nx`](../shape-nx/README.md) can change or go without touching it.
- **What a component rounds by a number of its own does not follow it**, and that is a fault of the component where the thing has a role.
