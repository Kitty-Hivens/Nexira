# packs

Installs, updates, repairs, detaches and deletes packs, and starts their games. It answers [`packs-api`](../packs-api/README.md) and draws nothing.

## Putting it into an assembly

Add `nexira.packs` to the build. It needs the launch module, which starts the games, and `PackRepository` and `AppFiles` on the class path. The rest it uses where it is there:

| Module      | What it is used for                                                     | Without it                        |
|-------------|-------------------------------------------------------------------------|-----------------------------------|
| `catalogue` | The sources packs are installed from and updated through, `PackSources` | Every source reads as not loaded  |
| `accounts`  | Who a game runs as                                                      | Nothing is launched               |
| `activity`  | The list of what is under way                                           | Nothing is told of the work       |
| `notices`   | Where the end of an install or an update is posted                      | Nothing is posted                 |
| `i18n`      | The language of the notices                                             | The notices show the message keys |

The module needs nothing of the application around it. It posts through `notices-api` and reads who plays from the accounts module, where the build carries them.

## What to know

- **The first read of any pack key but the settings sets going what the packs do by themselves**, once a run: an update a crash interrupted is rolled back, then the update pass runs, where the settings allow it. A build that draws nothing of the module does neither.
- **Its settings are its own**, in `settings/packs.json`: whether packs update by themselves, and what is done with a build on another Minecraft version or loader. An older launcher still finds both in `settings.json`.
- **The update pass never runs before the recovery ends**, and not at all after one that failed.
- **A source is asked for at every question**, so a source module brought in while the launcher runs is found by the next one.
- **Work on a pack is one at a time.** It is claimed in `InstanceWorkRegistry`, which the launch asks too.
- **An install that is cancelled or fails removes the folder it made**, and keeps the finished downloads for the next attempt.
- **Installing the archives themselves is not here**: the sources bring their installers, and a file is imported by the format that holds it, a `PackFormatContribution` of whatever module.
