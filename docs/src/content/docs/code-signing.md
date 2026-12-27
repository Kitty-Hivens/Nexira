---
title: Code signing policy
description: Which of Nexira's Windows files are signed, what Windows does with the ones that are not, and what the launcher sends over the network.
---

Nexira's Windows builds are not code signed with a certificate of the project yet. Windows shows the launcher as coming from an unknown publisher, and on a system with Smart App Control turned on it blocks the launcher outright. Smart App Control has no exception for a single app: the only way past it is to turn it off for the whole system.

## What is signed

- **The Java runtime inside the launcher.** Its files carry the signatures BellSoft gave them. The build takes BellSoft's signed copies rather than the unsigned ones the runtime is assembled from.
- **The Java a game runs on**, downloaded from BellSoft, signed. When BellSoft cannot be reached it comes from Adoptium instead, as Adoptium ships it.

## What is not signed

- `Nexira.exe` and the installer (`Nexira-*-Setup.exe`, `Nexira-*-Windows-arm64-Installer.exe`).
- The graphics library the interface draws with, unpacked on first start.
- The video decoding libraries (FFmpeg) that play moving wallpapers and videos, unpacked on first use.
- Files a game downloads for itself, such as the native libraries of its mod loader.

Libraries built by others keep the signature, or the lack of one, their authors gave them.

## How the builds are made

Every Windows release is built by GitHub Actions from this repository's source code, at the tag the release is cut from. The build scripts and the workflow that produce it ([`build_release.yml`](https://github.com/Kitty-Hivens/Nexira/blob/stable/.github/workflows/build_release.yml)) are part of that source. Nothing built on a developer's machine is published.

Nightly builds are cut from the development branch every night and are meant for testers.

Nexira is maintained by one person. A change proposed by anyone else arrives as a pull request and is reviewed before it is merged.

## Privacy

Nexira collects no telemetry, sends no analytics and uploads no crash reports. Crash reports and logs stay on your computer until you choose to share them. When you press "Report on GitHub", your browser opens GitHub's new-issue page with the report filled in, which means the report reaches GitHub as the page opens, before you submit it. Read it there and remove what you do not want to share.

What the launcher contacts by itself, without you asking:

- **GitHub**, at every start and every six hours after, to see whether there is a newer launcher, which tells GitHub the launcher's version, its platform and the language of the release notes. With no network it waits, and asks the name `api.github.com` every fifteen seconds until there is one. With mandatory updates on, it also reads a small file of the project's every five minutes.
- **The project's SMARTYcraft service** (`smartycraft-api-bridge.hivens.dev`), for the news on the home screen, and at start and before a game to ask whether your SMARTYcraft session still stands.
- **Mojang** (`launchercontent.mojang.com`), for the Minecraft news on the home screen. The request says nothing about you. Without the news widget on the home it is not made.
- **The sources of your packs**, Modrinth or the project's mirror, for the news of the ten you played last: which versions they have.
- **The project's mirror** (`smrt.hivens.dev`), at start, to update the mirror packs you installed, while automatic pack updates are on.

What the launcher contacts because you did something:

- **The project's SMARTYcraft service**, when you sign in to SMARTYcraft, enter a second-factor code or put on a skin or a cape there, and for the skin and cape of a SMARTYcraft account the launcher shows. A game of a SMARTYcraft pack joins its servers through it as well. What passes through it is below.
- **Mojang and Microsoft**: the game's files and libraries, Microsoft sign-in, and skins.
- **Modrinth**, when you browse or install from it, and when you open a pack's content: the launcher asks which project each installed file is, by its SHA-1, to offer updates.
- **The repositories of mod loaders and of libraries** a version needs: Fabric, Quilt, Legacy Fabric, Forge, NeoForge, LiteLoader, Maven Central, and GitHub for Cleanroom and lwjgl3ify.
- **BellSoft**, to download the Java a game needs, and **Adoptium** on GitHub where BellSoft cannot be reached. On Android, GitHub for the Java and the graphics libraries made for the phone.
- **The sites of pictures in a description**: a mod's or a pack's description shows the pictures its author embedded, from wherever they put them, and YouTube's image server for the preview of a video in it.
- **The video sites you link to**, when you play a video or set one as a background by its address. The launcher fetches it with yt-dlp, which it downloads from GitHub the first time.
- **The Minecraft servers in your packs' lists**, asked directly who is playing while their tiles are on screen, the way the game's own list asks them. No account goes with it.
- **An RSS or Atom feed** you set in the settings.
- **GitHub** for the pictures of the author and of the testers on the About page.

Each of those services has its own privacy policy, which applies to what you do there.

The launcher asks nothing of your local network. A name only the local network could answer, one ending in `.local` or a single word, is answered by the launcher itself as your own computer, so no multicast lookup leaves it and macOS has nothing to ask permission for.

### The SMARTYcraft service

Nexira reaches SMARTYcraft through a service of the project, `smartycraft-api-bridge.hivens.dev`, and in no other way, so what you send to SMARTYcraft passes through it. Our commitment is that it only passes it on: nobody running it reads what you send, and nothing of yours is written down, logged or kept.

| What passes through                      | What the service does with it                                                                                                                   |
|------------------------------------------|-------------------------------------------------------------------------------------------------------------------------------------------------|
| your login and password                  | sends them on to SMARTYcraft in the same request, the password hashed the way SMARTYcraft demands, and drops both                               |
| a second-factor code                     | sends it on. The sign-in it unlocks waits in memory for at most five minutes and is gone after                                                  |
| your session and the game's access token | builds them from SMARTYcraft's answer and hands them to the launcher without keeping them. An upload brings back what it needs                  |
| a skin or a cape you put on              | sends it on and does not keep it                                                                                                                |
| the game joining a server                | forwards it as it is, unread                                                                                                                    |
| the game's connection                    | reads one field of its first packet to put the server's name back and copies the rest, which the game and the server encrypt between themselves |
| your IP address                          | sees it, as any server you connect to does, and does not log it                                                                                 |

What of this can be checked, and what the checks do not prove, is on [the page about the service](../dev/bridge/).
