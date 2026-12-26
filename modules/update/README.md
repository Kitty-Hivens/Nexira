# update

The launcher's own update. It finds the newest release the person's channel may take, makes its set beside the running one from the files that changed, answers [`update-api`](../update-api/README.md) with every step of that, and keeps what the person chose about it.

## Putting it into an assembly

Bring `UpdateModule` in. It asks the host for nothing of its own:

- **The sets** are kept in the data directory's `app`, which it claims (`SetStore.DIR` of [`update-sets`](../update-sets/README.md)), so the host hands that entry over.
- **Files come** through the `TransferEngine` every module is offered, the release list and the notes included.
- **The version that runs** is what `AppInformation` says, so an assembly brings a provider of `nexira.app.information`.
- **The notes** are read in the languages of the language module where there is one, and in English where not.
- **A restart** is `HostActions.restart()` of `nexira.system` where the host can restart. Where it cannot, a set made runs from the next start.
- **An update that did not start** is posted through `notices-api` where something keeps the notices.

## What to know

- **Its settings are its own**, in `update.json`: the mode, the channel, nightlies, the floor. A launcher from before the move kept them in `settings.json`, so they are taken from there once and written back with every change.
- **It takes no update** in a build from source, in a launcher that trusts no release key, and on a phone, which is updated through its package. `UpdatePhase.Unavailable` says which.
- **It fetches what the running set lacks.** A layer that did not change is taken from it whole, and of one that did only the changed files come, by range requests into the layer's asset. `LayerView.patch` says so, and `LayerView.size` counts only what comes over the network. A packed layer, and any layer from a host that serves no ranges, comes whole.
- **It never gives up.** Without a network it waits for one, after a failure it tries again later, a cut transfer resumes, and nothing of the running set is touched until the new one is whole and checked.
- **An update that did not start is told once.** The installed launcher keeps in the set why it gave it up, and this reads it (`SetStore.givenUp`). `UpdatePhase.RolledBack` lasts until there is another version or the person asks for this one again with `UpdateKeys.Fetch`, and it is neither fetched nor switched to meanwhile.
- **The floor is advisory** unless the person keeps to it: a release published below `meta/update-channel.json`'s floor is `Mandatory` only then.
- **A release with no build for this computer** is `UpdatePhase.NotBuiltHere`, two days after it came out. Until then its build may still be added.
