# shape-nx

The nx provider of the shape axis: the corners the launcher is drawn with.

## Using it

A document that names `nexira.look.shape.nx` brings it in, and the look manager picks it for the axis `shape`. A preview or a test takes the same answers from `nxShapeAnswers()`.

## What to know

- **The numbers are here and nowhere else.** A component asks by role (`NxShapes.card`, `NxShapes.control`), so a corner changed in `NxShapes.kt` of this module changes it everywhere.
- **A component writes a corner of its own only where the thing is not a role**, a round button or a mark a few points wide.
- **`NxShapes.mark` of `nx-ui` follows the card**, as a share of the mark's side.
- **[`shape-rounded`](../shape-rounded/README.md) answers the same axis** with softer corners.
