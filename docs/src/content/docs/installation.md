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

Packs, settings and updates go to `%LOCALAPPDATA%\Nexira` with this one too. To keep them beside it, set `NEXIRA_DATA_DIR`, see [below](#where-your-data-lives).

**Windows on arm64 (beta)**

Take `Nexira-*-Windows-arm64-Installer.exe` or `Nexira-*-Windows-arm64-Portable.zip` . The x64 files work there too, through the emulation Windows has: slower, and with more of the old [versions of Minecraft](#which-minecraft-versions).

## Linux

1. Download `Nexira-x86_64.AppImage` (a nightly build is `Nexira-nightly-x86_64.AppImage`)
2. Make it executable and run:

```bash
chmod +x Nexira-x86_64.AppImage
./Nexira-x86_64.AppImage
```

The launcher updates itself into its data directory and leaves this file as it is, so it keeps its name and location. A nightly kept in the same folder is a separate file. Both work on the same data, one at a time.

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
3. If macOS blocks the first start, allow it in **System Settings → Privacy & Security**. On older versions of macOS a right click → **Open** does the same

:::note
**Apple Silicon** -- native build, and the only macOS build.  
**Intel** -- not built since 2.5.0. The media and vector libraries the launcher ships are no longer built for x86_64 macOS, so 2.4.10 is the last version with an Intel DMG.
:::

## Which Minecraft versions

The launcher declares no list of its own. It reads Mojang's version manifest and takes the libraries, the assets and the Java of a version from what that describes, so a new release is there as soon as Mojang publishes it. What starts depends on the machine:

|                                          | up to 1.12.2                             | 1.13 to 1.18.2                      | 1.19 and newer |
|------------------------------------------|------------------------------------------|-------------------------------------|----------------|
| Windows and Linux, x64                   | yes                                      | yes                                 | yes            |
| macOS (Apple Silicon) and Linux on arm64 | yes                                      | yes                                 | yes            |
| Windows on arm64                         | 1.12.2 on Cleanroom, 1.7.10 on lwjgl3ify | yes, but for Forge on 1.13 and 1.14 | yes            |
| Android                                  | 1.12.2 on Cleanroom, 1.7.10 on lwjgl3ify | from 1.14 on                        | up to 26.3     |

- **On arm64** the versions from 1.13 to 1.18.2 get a newer graphics library (LWJGL 3.3) in place of their own, which was never built for it.
- **On Windows on arm64** there is no Java 8, so what asks for it runs on Java 11. The versions up to 1.12.2 have no graphics library there either. The x64 build of the launcher starts those, through the emulation Windows has.
- **Forge** installs from 1.6.1 on. Before that it had no installer, and the one for 1.5.2 asks for a file that is no longer published.
- **Versions before 1.6** read their sounds out of the pack's own folder, so each such pack takes about 50 MB more.

The Java of a version is the one its loader declares, then the one the author of the pack named, then Mojang's.

## Android (beta)

1. Download `Nexira-*-Android-arm64.apk` on the phone
2. Open it and allow installing apps from that source when Android asks
3. Install and open Nexira

It needs Android 12 or newer on a 64-bit ARM phone. On the phone a game runs on LWJGL 3: Minecraft from 1.14 to 26.3, and 1.12.2 and 1.7.10 packs on Cleanroom or lwjgl3ify. Forge from 1.14 on and NeoForge are installed there by their own official installers, as on a desktop. From 26.3 on Minecraft opens its window through SDL, and the launcher brings a build of it for the phone. In those versions links in the game do not open, and the game draws through OpenGL, not Vulkan. A gamepad does not work on the phone yet.

The app does not look for a new version of itself: take the next one from the releases page and install it over this one. Modules from a jar do not load on a phone, and the interface cannot be rearranged there.

## First launch

1. Press the player on the left panel and sign in. SMARTYcraft's servers take a SMARTYcraft account, and every other pack takes a Microsoft one
2. Pick a pack: the first tile of **All packs** at the bottom of the home opens the catalogue, where the packs of SMARTYcraft's servers are under the source **Hivens**. The same tile brings a pack in from a file or makes one of your own
3. Hit **Play**. The launcher fetches the game, its files and the Java it needs by itself

A server's pack is kept as its server wants it: a mod you put into its `mods` folder yourself is taken out at the next start.

### Upgrading from Aura

Nexira no longer carries Aura's data over by itself. Versions up to 2.4.10 do: start one of them once, let it copy the data, then update.

## Where your data lives

| Platform | Path                                                      |
|----------|-----------------------------------------------------------|
| Windows  | `%LOCALAPPDATA%\Nexira`                                   |
| macOS    | `~/Library/Application Support/Nexira`                    |
| Linux    | `$XDG_DATA_HOME/nexira` (default `~/.local/share/nexira`) |

The install directory is separate -- `%LocalAppData%\Nexira\Programs` (Windows installer) or the AppImage location on Linux. User data (clients, settings, skin cache, crash reports, logs) lives at the paths above, and so do the launcher's own updates, in `app/`: the installed launcher starts the newest one from there, and where that one does not come up, the version it was installed with, then the one before.

To override the default location for any platform, set the `NEXIRA_DATA_DIR` environment variable to an absolute path before launching. Alternatively, **Settings → Advanced → Data directory → Move...** picks a new location through a native folder picker and applies the move on next start.
