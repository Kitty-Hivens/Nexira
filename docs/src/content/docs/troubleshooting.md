---
title: Troubleshooting
description: Common issues and how to fix them.
---

## Where are the logs?

|                | Path                                                       |
|----------------|------------------------------------------------------------|
| Crash reports  | `<data dir>/crash-reports/`                                |
| Session logs   | `<data dir>/logs/launcher.log`                             |
| Console output | the console at the bottom of the left panel → **Copy All** |

`<data dir>` is `%LOCALAPPDATA%\Nexira` (Windows), `~/Library/Application Support/Nexira` (macOS), or `$XDG_DATA_HOME/nexira` (Linux). See [Installation](/Nexira/installation/) for the full table.

:::tip[Reporting a bug?]
**Settings → Diagnostics → Create diagnostic bundle** packs redacted logs, crash reports, the action ring and system info into a single ZIP. The companion **Report on GitHub with bundle** button copies the ZIP path to clipboard and opens a pre-filled issue form. [Open a bug report directly →](https://github.com/Kitty-Hivens/Nexira/issues/new?template=bug_report.md)
:::

---

## Launcher won't start

**Windows -- crashes silently before the window appears**

Make sure you're running the official installer or portable ZIP from the [releases page](https://github.com/Kitty-Hivens/Nexira/releases/latest), not an older third-party build. Check `%LOCALAPPDATA%\Nexira\logs\launcher.log` for the actual crash stack.

**Linux -- AppImage won't run**

Install FUSE:

```bash
# Ubuntu/Debian
sudo apt install libfuse2

# Arch
sudo pacman -S fuse2
```

**Linux -- blank window or crash on Wayland**

The launcher asks for Wayland first and goes through XWayland where it cannot have it. There are no variables to set. If the window does not appear, check that these libraries are installed:

```bash
# Arch
sudo pacman -S fontconfig freetype2 libglvnd

# Debian/Ubuntu
sudo apt install libfontconfig1 libfreetype6 libgl1
```

---

## Login issues

**How signing in reaches SMARTYcraft**

Signing in goes through a service of ours, which carries a certificate that validates, so a sign-in no longer asks you to accept SMARTYcraft's own expired one. The service receives your login and password, passes the hashed password on in the same request and keeps neither.

**"Wrong password" or "There is no account with this username"**

Check your credentials on [smartycraft.ru](https://www.smartycraft.ru). The launcher uses the same login as the website.

**2FA accounts**

Two-factor authentication works. Signing in on an account that has it asks for the code and completes the login.

What to know about it: SMARTYcraft ends the previous session every time an account signs in. So before a launch the launcher asks whether the session it has still stands, and signs in again, with a fresh code, only where it does not or where nobody could say: after you signed in somewhere else, or once SMARTYcraft has ended it. The launcher never signs such an account in on its own as it starts, and while a game is running it asks nothing and replaces no session, so opening it while you are in game leaves that game alone.

**"This pack needs a Minecraft licence"**

A pack that is not bound to a SMARTYcraft server wants a licence, the ones from Modrinth and your own included. Sign in to a Microsoft account: press the player on the left rail, then **Add an account** if one is signed in already, and pick Microsoft. Until Microsoft approves the launcher for Minecraft's services that sign-in stops at its last step, and such a pack does not start. The packs of the project's servers start with a SMARTYcraft account.

**Offline mode**

The switch in the settings starts the game without the account's token, and the launcher signs in nowhere as it starts. Single player works with no network, and servers that check accounts refuse you. A game starts this way only for an account you have signed in to before, with the service the pack needs. Where that sign-in has run out, the notice about it offers **Play offline** as well.

---

## Game won't launch

**Files keep re-downloading every time**

Normal at the first start and after an update of the pack. If it goes on, something changes the mods of a server's pack, and the launcher puts them back at every start.

**Game crashes immediately**

Open the console at the bottom of the left panel and look for Java errors. Common causes:

- Not enough RAM -- raise it in the pack's **Pack settings → Memory**
- Incompatible mod -- switch mods off one by one under **Content** in a pack of your own. A pack from Modrinth or the mirror keeps its mods as its author set them until you detach it in its settings, and a detached pack gets no more updates

**Custom JVM flags break the launch**

The arguments of a pack are in its settings: a line to type your own in, and a **Builder** with presets, the garbage collector, JIT and the rest. If they break the launch, take them out there.

---

## Network issues

**News feed empty**

SMARTYcraft's news come from the project's service, `smartycraft-api-bridge.hivens.dev`, and need no account. An empty feed means the service was not reached from your network. Open `https://smartycraft-api-bridge.hivens.dev/.well-known/bridge` in a browser: it answers with the version the service runs. If it does not open, a VPN is the workaround, or a proxy that takes the traffic of every program: the launcher does not read the system's proxy settings.

**Stale data dir warnings**

If you moved the data directory through **Settings → Advanced → Data directory**, the relocation applies on the next launcher start. The bootstrap config at `~/.nexira.conf` records the target; check that file if migration appears stuck.
