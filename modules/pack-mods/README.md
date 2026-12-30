# pack-mods

Puts a project of a source into a pack: plans the install whole, fetches each file beside its folder, checks it against the digest its source published and swaps it in. It answers [`pack-mods-api`](../pack-mods-api/README.md) and draws nothing.

## Using it

Bring `PackModsModule` in beside `PacksModule`. It makes its installer itself. From the services it takes the downloads (`TransferEngine`), the packs (`PackRepository`, `InstanceWorkRegistry`, `RunningPackSource`), `InstanceContentScanner` and `FileHashes`. The folder is the one `AppFiles` answers. Without the launch a loader runs only the builds made for it.

## What to know

- **What a pack takes is its source's to say.** A pack of the person's own takes anything. Where `SourcePackWork.keepsModsToTheBuild` is set no mod goes in, and any other pack takes files only while it keeps a record of its own.
- **`mods/` is not touched while the pack's game runs.** Resource packs and shaders are.
- **The updates of files a pack already has are not here yet.** They are still `InstanceContentUpdater` of the engine.
