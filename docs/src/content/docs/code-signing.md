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
- **The project's SMARTYcraft service** (`smartycraft-api-bridge.hivens.dev`), for the news on the home screen.
- **The project's mirror** (`smrt.hivens.dev`), at start, to update the mirror packs you installed, while automatic pack updates are on.

What the launcher contacts because you did something:

- **The project's SMARTYcraft service**, when you sign in to SMARTYcraft, enter a second-factor code or put on a skin or a cape there. It receives your login and password, passes them on to SMARTYcraft and keeps neither, see [the architecture page](../dev/architecture/). A game of a SMARTYcraft pack joins its servers through it as well.
- **SMARTYcraft's site**, for the skin of a SMARTYcraft account shown in the launcher, by its name.
- **Mojang and Microsoft**: the game's files and libraries, Microsoft sign-in, and skins.
- **Modrinth**, when you browse or install from it, and when you open a pack's content: the launcher asks which project each installed file is, by its SHA-1, to offer updates.
- **The repositories of mod loaders and of libraries** a version needs: Fabric, Quilt, Legacy Fabric, Forge, NeoForge, LiteLoader, Maven Central, and GitHub for Cleanroom and lwjgl3ify.
- **BellSoft**, to download the Java a game needs, and **Adoptium** on GitHub where BellSoft cannot be reached. On Android, GitHub for the Java and the graphics libraries made for the phone.
- **The sites of pictures in a description**: a mod's or a pack's description shows the pictures its author embedded, from wherever they put them, and YouTube's image server for the preview of a video in it.
- **The video sites you link to**, when you play a video or set one as a background by its address. The launcher fetches it with yt-dlp, which it downloads from GitHub the first time.
- **An RSS or Atom feed** you set in the settings.
- **GitHub** for the author's picture on the About page.

Each of those services has its own privacy policy, which applies to what you do there.
