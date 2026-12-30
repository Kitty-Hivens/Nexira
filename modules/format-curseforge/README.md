# format-curseforge

The export of a CurseForge pack, a `.zip` with a `manifest.json`, as a format a pack is imported from. A `PackFormatContribution` of [`packs-api`](../packs-api/README.md).

## Putting it into an assembly

Bring `CurseForgeFormatModule` in beside `PacksModule`. From the services it takes `RuntimeProvisioner` and `PackRepository`. The folder is the one `AppFiles` answers.

## What to know

- **The mods of the pack are not fetched.** The export names them by numbers only CurseForge's own API resolves, which needs a key. What the export carries itself is installed, and the notes of the pack say how many mods are missing.
- **The pack it makes is a local one**, since there is nowhere to ask for its next build.
- **An archive is an export where its manifest names a version of Minecraft.** Many other archives have a `manifest.json`.
