---
title: Installation
description: How to install Nexira on Windows, Linux and macOS.
---

Download the latest release from [GitHub Releases](https://github.com/Kitty-Hivens/Nexira/releases/latest).

## Windows

Windows releases are not code signed yet. On a system with Smart App Control turned on, Windows blocks the launcher, and the only way past it is to turn Smart App Control off. See the [code signing policy](../code-signing/).

**Installer (recommended)**

1. Download `Nexira-*-Setup.exe`
2. Run it -- no admin rights required
3. The launcher installs to `%LocalAppData%\Nexira\Programs`

**Portable**

1. Download `Nexira-*-Windows-Portable.zip`
2. Extract anywhere
3. Run `Nexira.exe`

**Windows on arm64 (beta)**

Take `Nexira-*-Windows-arm64-Installer.exe` or `Nexira-*-Windows-arm64-Portable.zip` instead. The x64 files work there too, through the emulation Windows has, and slower.

## Linux

1. Download `Nexira-x86_64.AppImage` (a nightly build is `Nexira-nightly-x86_64.AppImage`)
2. Make it executable and run:

```bash
chmod +x Nexira-x86_64.AppImage
./Nexira-x86_64.AppImage
```

The launcher updates itself into its data directory and leaves this file as it is, so it keeps its name and location. A nightly kept in the same folder is a separate file, and the two never touch each other.

On a 64-bit ARM machine take `Nexira-aarch64.appimage` (beta, a nightly build is `Nexira-nightly-aarch64.appimage`). Its ending is in lower case on purpose, so that an older launcher does not take it for its own update.

:::tip
Most desktop environments let you right-click → Properties → Allow executing as program.
:::

:::note[FUSE required]
AppImage requires FUSE. On Ubuntu 22.04+ it may not be installed by default:

```bash
sudo apt install libfuse2
```
:::

## macOS

1. Download `Nexira-*.dmg`
2. Open the DMG and drag the app to Applications
3. On first launch, right-click → **Open** if macOS blocks it

:::note
**Apple Silicon** -- native build, and the only macOS build.  
**Intel** -- not built since 2.5.0. The media and vector libraries the launcher ships are no longer built for x86_64 macOS, so 2.4.10 is the last version with an Intel DMG.
:::

## Which Minecraft versions

The launcher declares no oldest version of its own. It reads Mojang's version manifest and launches what that describes, so the list of versions is Mojang's rather than ours, and the Java each one needs is resolved per version: a loader's declaration wins over Mojang's, which wins over the launcher's fallback.

The real limit is the assets. From **1.7.3** Mojang publishes the asset index the launcher builds, hashed objects in a shared store, and everything from there to the newest release is complete.

Older versions ask for one of two other layouts, and the launcher builds neither. Checked against Mojang's manifest rather than inferred: 1.6 through 1.7.2 carry the `legacy` index marked `virtual`, whose files have to be written out by name before the game starts, and 1.5.2 and older carry the `pre-1.6` index marked `map_to_resources`, whose files go into the game directory itself. Those versions start, and they start without the sounds and the language files those layouts carry. A notice says so before the game is up.

So 1.5 and 1.6 packs run in a degraded state rather than not at all, which is why LiteLoader, whose own range begins at 1.5, is offered.

1.7.10 is not a floor of ours. It is simply the oldest server the project runs, which is where that number came from.
## Android (beta)

1. Download `Nexira-*-Android-arm64.apk` on the phone
2. Open it and allow installing apps from that source when Android asks
3. Install and open Nexira

It needs Android 12 or newer on a 64-bit ARM phone. On the phone a game runs on LWJGL 3: Minecraft from 1.14 to 26.2, and 1.12.2 and 1.7.10 packs on Cleanroom or lwjgl3ify. Forge from 1.13 on and NeoForge are installed there by their own official installers, as on a desktop. From 26.3 on Minecraft opens its window through SDL, which there is no build of for a phone yet, so those versions are refused there by name.

## First launch

1. Log in with your SMARTYcraft credentials
2. Select a server
3. Hit **Play** -- the launcher syncs game files automatically on first run

### Upgrading from Aura

Nexira no longer carries Aura's data over by itself. Versions up to 2.4.10 do: start one of them once, let it copy the data, then update.

## Where your data lives

| Platform | Path                                                      |
|----------|-----------------------------------------------------------|
| Windows  | `%LOCALAPPDATA%\Nexira`                                   |
| macOS    | `~/Library/Application Support/Nexira`                    |
| Linux    | `$XDG_DATA_HOME/nexira` (default `~/.local/share/nexira`) |

The install directory is separate -- `%LocalAppData%\Nexira\Programs` (Windows installer) or the AppImage location on Linux. User data (clients, settings, skin cache, crash reports, logs) lives at the paths above, and so do the launcher's own updates, in `app/`: the installed launcher starts the newest one from there, and goes back to the one before if it does not come up.

To override the default location for any platform, set the `NEXIRA_DATA_DIR` environment variable to an absolute path before launching. Alternatively, **Settings → Advanced → Data directory → Move...** picks a new location through a native folder picker and applies the move on next start.
