<div align="center">
  <h1>Nexira</h1>
</div>

<div align="center">

[![Last Release](https://img.shields.io/github/v/release/Kitty-Hivens/Nexira?style=for-the-badge&color=BB86FC&logo=github&logoColor=D9E0EE&labelColor=1E202B)](https://github.com/Kitty-Hivens/Nexira/releases/latest)
[![Docs](https://img.shields.io/badge/docs-online-BB86FC?style=for-the-badge&logo=astro&logoColor=D9E0EE&labelColor=1E202B)](https://kitty-hivens.github.io/Nexira/)
[![License](https://img.shields.io/badge/license-GPLv3-86dbd7?style=for-the-badge&logoColor=D9E0EE&labelColor=1E202B)](LICENSE)
[![Platform](https://img.shields.io/badge/Windows%20%7C%20Linux%20%7C%20macOS%20%7C%20Android-x64%20and%20arm64-86dbce?style=for-the-badge&logoColor=D9E0EE&labelColor=1E202B)](#installation)

</div>

<div align="center">
  <h3>An unofficial launcher for <a href="https://www.smartycraft.ru">SMARTYcraft</a>, and for almost any other Minecraft.<br>Windows, Linux, macOS and Android, with no Java to set up by hand.</h3>
</div>

<div align="center">

**English** · [Русский](README.ru.md)

</div>

---

## What it runs

- **Minecraft from 1.6 to the newest release.** The list is Mojang's own, so a new version is there as soon as it is out. A computer on arm64, every Mac among them, and a phone run fewer: [which run where](https://kitty-hivens.github.io/Nexira/installation/#which-minecraft-versions).
- **Fabric, Quilt, Legacy Fabric, NeoForge, LiteLoader, Forge from 1.12.2 on**, Cleanroom for 1.12.2 and lwjgl3ify for 1.7.10.
- **SMARTYcraft's servers**, with the mods of a pack checked before every start.
- **Packs from Modrinth and from the project's mirror**, a Modrinth archive, and packs you put together yourself. Mods, resource packs and shaders install from Modrinth. A CurseForge archive brings its settings, and the launcher names the mods left for you to download.
- **The Java each of them needs**, fetched and kept by the launcher.

## What it is like

- The home is made of widgets you place yourself, with themes, wallpapers (video ones too) and a music player.
- A pack's update keeps your worlds and your servers, keeps your settings unless the new version brings its own, and leaves a restore point to go back to.
- On a computer the launcher updates itself by the files that changed, checks them against a signed list and keeps the version before.
- On a computer modules add widgets, pages, loaders, sources of packs or a whole look. Each is one jar.
- No telemetry, no analytics of you, no crash reports sent anywhere. What it contacts and why is [written down](https://kitty-hivens.github.io/Nexira/code-signing/#privacy).
- English, Russian, German and Japanese.

## Next to the official SMARTYcraft launcher

Compared with version 3.6.5 of the official one, from May 2026.

|                            | Nexira                                      | The official launcher                                                                                                                                              |
|----------------------------|---------------------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Minecraft versions         | 1.6 to the newest                           | 1.7.10, 1.12.2, 1.16.5, 1.18.2 and 1.21.1                                                                                                                          |
| What can be played         | the project's servers, Modrinth, your own   | the project's servers                                                                                                                                              |
| Linux and macOS            | yes                                         | 1.7.10 and 1.12.2 at most, by its code                                                                                                                             |
| Java                       | the one a version needs, downloaded for you | its own with 1.21.1 on Windows, the Java 8 you installed for the older ones                                                                                        |
| Sent along with a sign-in  | the login and the password                  | the login, a hash of the password, the MAC address, the system, the Java version and its path, and a mark of your machine that stays after the launcher is removed |
| The game's token at a join | over an encrypted connection                | over plain http                                                                                                                                                    |
| Phones                     | Android, in beta                            | none                                                                                                                                                               |
| Source code                | open, GPLv3                                 | closed                                                                                                                                                             |

A sign-in to SMARTYcraft goes through a service of this project, which passes it on and keeps neither your login nor your password. That service is open source too, and [its page](https://kitty-hivens.github.io/Nexira/dev/bridge/) says what it sees. [The whole comparison](https://kitty-hivens.github.io/Nexira/official-launcher/) has the rest, what the official one does and Nexira does not included.

## With a Minecraft licence

A SMARTYcraft account is needed for SMARTYcraft's servers and for nothing else. Any other pack plays as your own Microsoft account, and both can be signed in side by side: the launcher takes the one a pack needs.

> [!IMPORTANT]
> Microsoft lets only the launchers it has approved into Minecraft's services, and Nexira is not approved yet. Until it is, signing in with Microsoft stops at its last step, and a pack that needs a licence does not start.

## Installation

Everything is on the page of the [**latest release**](https://github.com/Kitty-Hivens/Nexira/releases/latest).

| Platform                 | Tier   | File                                   |
|--------------------------|--------|----------------------------------------|
| Windows                  | tier-1 | `Nexira-*-Setup.exe`                   |
| Windows (portable)       | tier-1 | `Nexira-*-Windows-Portable.zip`        |
| Windows arm64            | beta   | `Nexira-*-Windows-arm64-Installer.exe` |
| Windows arm64 (portable) | beta   | `Nexira-*-Windows-arm64-Portable.zip`  |
| Linux                    | tier-1 | `Nexira-x86_64.AppImage`               |
| Linux arm64              | beta   | `Nexira-aarch64.appimage`              |
| macOS (Apple Silicon)    | tier-1 | `Nexira-*-aarch64.dmg`                 |
| Android 12+ (arm64)      | beta   | `Nexira-*-Android-arm64.apk`           |

Steps for each of them, and what runs on a phone, are in the [documentation](https://kitty-hivens.github.io/Nexira/installation/).

<details>
  <summary>What the tiers mean</summary>

Nexira is built and tested by one maintainer. A tier says how well a build is tried before it is published, not how good the code is.

- **tier-1.** Built for every release. The Windows and Linux ones are tried by hand. The macOS one is started by the pipeline on a real Mac, and nobody tries it by hand. Bug reports are acted on first.
- **beta, Windows and Linux on arm64.** The pipeline builds them and checks that they start and draw. Nobody has used one by hand yet. A release may go out without them.
- **beta, Android.** Tried by hand on a phone, and it runs fewer versions than a computer does. A release may go out without it.

An Intel Mac has had no build since 2.5.0. The video and vector libraries the launcher ships are no longer built for it, since a binary cross-compiled on Apple Silicon cannot be loaded there to be checked. 2.4.10 is the last version with one.

Anything else, FreeBSD for example, may work and is not tested. Patches are welcome.
</details>

## Contributing

Forks and pull requests are welcome. [CONTRIBUTING.md](CONTRIBUTING.md) says how, and the [architecture page](https://kitty-hivens.github.io/Nexira/dev/architecture/) says where things are.

---

> ※ Licensed under the GNU General Public License, either version 3 of the License, or (at your option) any later version.

> ※ Not affiliated with or endorsed by SMARTYcraft.
