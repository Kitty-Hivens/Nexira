# launch

Starts a game and follows it: the Java, the runtime its loader asks for, the command line, the process and its output. Answers [`launch-api`](../launch-api/README.md).

## Adding it to an application

List `LaunchModule` among the modules, and offer what it reads:

| Service          | What for                                                                                                                                                                                                                                  |
|------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `SettingsStores` | Keeps the defaults, in `settings/launch.json`. [`settings-files`](../../artifacts/settings-files/README.md) answers it.                                                                                                                   |
| `LaunchStates`   | Where the launch stands, over the `LauncherController`. Needed once something reads `LaunchKeys.Launch` or `CurrentLaunch`, as the accounts do before they ask about a session. `LeftGame` is one for an application that starts no game. |
| `LoaderSetups`   | What a mod loader is handed. Needed once a pack with a loader is started.                                                                                                                                                                 |

Each is asked for when it is first read, so an application that only shows the defaults offers `SettingsStores` and nothing else.

`Declarations.launchPipeline()` of the engine declares the controller and the rest of the machinery.

## What a game is launched with

`LauncherController` takes the pack's own `InstanceRuntime` and fills in what the pack leaves alone:

```kotlin
val launched = pack.runtime.filledFrom(defaults)
```

A page that shows a pack's settings calls the same function, so it shows what the launch will use.

- **Memory:** the pack's own, then the default, then a size worked out from the machine and the pack's earlier sessions. `-Xmx` typed into the arguments wins over all three.
- **Arguments:** null in a pack takes the default, and an empty text is none at all. Where neither sets any, a desktop starts the game with the ones Mojang puts into the file of the version (`MojangFlags`, from 26.1 on), all but the heap. Not on a Java the person chose, nor on another major than they were picked for.
- **Class and call of the game:** the class is the one the file of the version names, unless a loader brings its own. 1.6.4 and older take the session in one piece and are called as that file writes it (`MojangVersion.gameTemplate`), every later version with the same names, which `GameCommandBuilder` holds.
- **Sounds and the other assets:** out of one store for all packs, by their hash. Minecraft 1.6 to 1.7.2 reads them by name and gets one folder for all packs, 1.5.2 and older reads them out of the pack and gets them in its `resources/`. A file that is there stays, so a sound a player replaced is not put back.
- **Window:** one answer. A pack that sets the full screen or the size takes neither from the defaults.

## Right on a server or in a world

`LauncherController.launchPackInstance` takes a `LaunchTarget`, and `TargetArguments` reads out of the version file of the game how it is told:

| Minecraft      | A server                                                 | A world                               |
|----------------|----------------------------------------------------------|---------------------------------------|
| 1.20 and newer | `--quickPlayMultiplayer`, the address as the list has it | `--quickPlaySingleplayer`, the folder |
| 1.6 to 1.19.4  | `--server` and `--port`, where the server stands         | Not at all                            |
| 1.5.2 or older | Not at all                                               | Not at all                            |

- **The arguments stand behind those of the loader**, and every loader hands them on to the game.
- **The record of a domain (`_minecraft._tcp`) is asked for before `--server`**, since up to 1.16.5 the game does not ask. Where the system has no way to, on a phone say, the game goes to the address as it was typed.
- **A version with no way there starts all the same** and opens in its menu, with a line in the console.
- **The pack's own server is left out where the session has no token.** One that was named for the launch is tried in any case.

## On a computer with an arm64 processor

Some of what a version of the game names was never built for arm64. The launch puts something else in its place there, and nowhere else:

| Minecraft      | What it runs on                                                                                 |
|----------------|-------------------------------------------------------------------------------------------------|
| up to 1.12.2   | LWJGL 2 with the natives HMCL builds, on Linux and macOS.                                       |
| 1.13 to 1.18.2 | LWJGL 3.3.2 on Linux and Windows and 3.3.1 on macOS, jars and natives, in place of 3.1 and 3.2. |
| from 1.19 on   | Its own LWJGL, with the natives Mojang does not list for Linux taken from LWJGL.                |

- **macOS** gets two more: the bridge to Objective-C, and for 1.12 to 1.13.2 the narrator. The GLFW jar there is one that sets no icon.
- **Windows** has no Java 8 for arm64, so what asks for it runs on 11. Forge for 1.13 and 1.14 does not start on that one. Minecraft up to 1.12.2 has no natives there and needs Cleanroom or lwjgl3ify.
- **A loader that brings a LWJGL keeps it.**

The files are pinned by their digests in `Arm64Libraries.kt` and `LwjglNatives.kt`.

## A game that outlives the launcher

`running-game.json` in the data folder names the pack that is played and its process while a game is up. A launcher that is made while that process still runs takes the game up: `state` is `GameRunning`, `runningPackInstanceId` is its pack, Stop ends it, and its hours are counted from then on. The host answers whether the process is that game in `GameHost.find`, and null is right where games do not outlive the launcher.

## What is not a module yet

Who plays is asked of [`GameSessions`](../../modules/account-sessions-api/README.md), and a build that carries no accounts starts every pack with no token. The controller still reads packs and settings out of `client-core`, and the pages call some of its types directly. New code reads the keys.
