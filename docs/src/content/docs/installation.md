---
title: Installation
description: How to install Nexira on Windows, Linux, macOS and Android, and which versions of Minecraft it runs.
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

1. Download `Nexira-*-aarch64.dmg`
2. Open the DMG and drag the app to Applications
3. On first launch, right-click → **Open** if macOS blocks it

:::note
**Apple Silicon** -- native build, and the only macOS build.  
**Intel** -- not built since 2.5.0. The media and vector libraries the launcher ships are no longer built for x86_64 macOS, so 2.4.10 is the last version with an Intel DMG.
:::

## Which Minecraft versions

The launcher declares no oldest version of its own. It reads Mojang's version manifest and launches what that describes, so the list of versions is Mojang's rather than ours, and the Java each one needs is resolved per version: a loader's declaration wins over Mojang's, which wins over the launcher's fallback.

The real limit is the assets. From **1.7.3** Mojang publishes them as hashed objects in a shared store. 1.6 through 1.7.2 read the same objects by name, out of a `legacy` index marked `virtual`, and the launcher lays them out so once for all packs. Everything from 1.6 to the newest release is complete.

Versions 1.5.2 and older carry the `pre-1.6` index marked `map_to_resources`, whose files go into the game directory itself, and the launcher does not build that layout. Those versions start, and they start without the sounds and the language files it carries. A notice says so before the game is up.

So 1.5 packs run in a degraded state rather than not at all, which is why LiteLoader, whose own range begins at 1.5, is offered.

1.7.10 is not a floor of ours. It is simply the oldest server the project runs, which is where that number came from.

## Android (beta)

1. Download `Nexira-*-Android-arm64.apk` on the phone
2. Open it and allow installing apps from that source when Android asks
3. Install and open Nexira

It needs Android 12 or newer on a 64-bit ARM phone. On the phone a game runs on LWJGL 3: Minecraft from 1.14 to 26.3, and 1.12.2 and 1.7.10 packs on Cleanroom or lwjgl3ify. Forge from 1.13 on and NeoForge are installed there by their own official installers, as on a desktop. From 26.3 on Minecraft opens its window through SDL, and the launcher brings a build of it for the phone. A gamepad does not work in those versions yet, links in the game do not open, and the game draws through OpenGL there, not Vulkan.

## First launch

1. Press the player on the left panel and sign in. SMARTYcraft's servers take a SMARTYcraft account, and every other pack takes a Microsoft one
2. Pick a pack in the catalogue, bring one in from a file, or make your own: all three are behind the first tile of **All packs** at the bottom of the home
3. Hit **Play**. The launcher fetches the game, its files and the Java it needs by itself

Microsoft has not approved the launcher for Minecraft's services yet, so for now that sign-in stops at its last step, and packs that need a licence do not start.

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
