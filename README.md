<div align="center">
  <h1>Nexira</h1>
</div>

<div align="center">

[![Last Release](https://img.shields.io/github/v/release/Kitty-Hivens/Nexira?style=for-the-badge&color=BB86FC&logo=github&logoColor=D9E0EE&labelColor=1E202B)](https://github.com/Kitty-Hivens/Nexira/releases/latest)
[![Docs](https://img.shields.io/badge/docs-online-BB86FC?style=for-the-badge&logo=astro&logoColor=D9E0EE&labelColor=1E202B)](https://kitty-hivens.github.io/Nexira/)
[![License](https://img.shields.io/badge/license-GPLv3-86dbd7?style=for-the-badge&logoColor=D9E0EE&labelColor=1E202B)](LICENSE)
[![Platform](https://img.shields.io/badge/Windows%20%7C%20Linux%20%7C%20macOS-supported-86dbce?style=for-the-badge&logoColor=D9E0EE&labelColor=1E202B)](#)

</div>

<div align="center">
  <h3>An unofficial launcher for <a href="https://www.smartycraft.ru">SMARTYcraft</a>.<br>Works on Windows, Linux and macOS — no manual Java setup required.</h3>
</div>

---

<details>
  <summary>Features</summary>

- All servers: 1.7.10, 1.12.2, 1.21.1 (NeoForge)
- Automatic file sync and integrity check before every session
- Auto-update with SHA256 verification
- Skin upload and preview
- Offline mode
- Custom themes and backgrounds
- System tray, optional mods per server
- Russian, English, German
</details>

<details>
  <summary>Installation</summary>

| Platform                 | Tier   | File                                   |
|--------------------------|--------|----------------------------------------|
| Windows                  | tier-1 | `Nexira-*-Setup.exe`                   |
| Windows (portable)       | tier-1 | `Nexira-*-Windows-Portable.zip`        |
| Windows arm64            | beta   | `Nexira-*-Windows-arm64-Installer.exe` |
| Windows arm64 (portable) | beta   | `Nexira-*-Windows-arm64-Portable.zip`  |
| Linux                    | tier-1 | `Nexira-x86_64.AppImage`               |
| Linux arm64              | beta   | `Nexira-aarch64.appimage`              |
| macOS Apple Silicon      | tier-1 | `Nexira-*-aarch64.dmg`                 |

→ [**Latest Release**](https://github.com/Kitty-Hivens/Nexira/releases/latest)

For detailed instructions see the [documentation](https://kitty-hivens.github.io/Nexira/).
</details>

<details>
  <summary>Platform support tiers</summary>

Nexira is built and validated by a single maintainer on the platforms below.
Tier choice reflects how confidently each release is exercised before publish,
not the quality of the code path itself.

  - **tier-1 — supported.** Built in the release pipeline on every tag. Tested
    end-to-end on at least one machine before the release is cut. Bug reports
    are acted on directly. Covers Windows x86_64, Linux x86_64 (AppImage),
    macOS Apple Silicon (aarch64).
  - **beta — built, and started by machines alone.** Windows and Linux on arm64.
    The pipeline builds them and checks that they start and draw, and nobody has
    used one by hand yet. A release may go out without them.

Intel macOS was a community-tier asset until 2.4.10 and is not built any more.
The libraries the launcher ships stopped being built for it: there is no
macos-x64 media bundle and no macos-x64 vector library, both for one reason,
that such a binary is cross-compiled on an Apple Silicon machine and an arm JVM
cannot load it, so nobody can run it before a person does. The last version
with an Intel build is 2.4.10.

For platforms not listed (FreeBSD, etc.) the launcher likely runs
under reasonable JVM availability but isn't tested. Patches welcome.
</details>

<details>
  <summary>Contributing</summary>

Forks and PRs are welcome. Code is GPL-3.0-or-later — take it and do whatever.  
See [CONTRIBUTING.md](CONTRIBUTING.md) for details.
</details>

---

> ※ Licensed under the GNU General Public License, either version 3 of the License, or (at your option) any later version.

> ※ Not affiliated with or endorsed by SMARTYcraft.  
> ※ Protocol constants reverse-engineered from [`Kitty-Hivens/smrt-deco`](https://github.com/Kitty-Hivens/smrt-deco).
