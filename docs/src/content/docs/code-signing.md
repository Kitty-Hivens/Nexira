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

Nexira collects no telemetry, sends no analytics of you and uploads no crash reports. Crash reports and logs stay on your computer until you choose to share them. When you press "Report it" after a crash, your browser opens GitHub's new-issue page with the report filled in, which means the report reaches GitHub as the page opens, before you submit it. Read it there and remove what you do not want to share.

Whoever answers a request sees your IP address, and most are told the launcher's name and version. What else goes with it is said below.

What the launcher contacts by itself, without you asking:

- **GitHub**, at every start and every six hours after, to see whether there is a newer launcher, and to download it, unless you set updates to ask first. The names of the files it takes tell GitHub your platform and the language of the release notes. With no network it waits, and asks the name `api.github.com` every fifteen seconds until there is one. With mandatory updates on, it also reads a small file of the project's every five minutes. On Android the app does not look.
- **The project's SMARTYcraft service** (`smartycraft-api-bridge.hivens.dev`), for SMARTYcraft's news, for the skin of your SMARTYcraft account by its name, and at start and before a game to ask whether your session still stands, which takes the token of that session. Where it does not stand, or nobody could say, the launcher signs in again with the login and the password it keeps. An account with a second factor is not signed in at start.
- **Microsoft and Mojang**, at start and before a game, to renew the sign-in of a Microsoft account you keep here.
- **Mojang** (`launchercontent.mojang.com`), for the Minecraft news, while a list of news shows them.
- **Modrinth and the project's mirror** (`smrt.hivens.dev`), at start, for the icon and the banner of every pack you installed from them, and for the news of the ten you played last. While automatic pack updates are on, for new versions of all of them, which are then installed.

What the launcher contacts because you did something:

- **The project's SMARTYcraft service**, when you sign in to SMARTYcraft, enter a second-factor code or put on a skin or a cape there. A game of a SMARTYcraft pack joins its servers through it as well. What passes through it is below.
- **Mojang and Microsoft**: the game's files and libraries, Microsoft sign-in, and skins. The sign-in goes to `login.live.com`, Xbox Live and Minecraft's services, and Microsoft is told that it is the launcher of Minecraft that asks, see [why](../official-launcher/#with-a-minecraft-licence). Your password is typed on Microsoft's page and never reaches Nexira.
- **Modrinth and the project's mirror**, when you browse or install from them, and when you open a pack's content: the launcher asks which project each installed file is, by its SHA-1, to offer updates. A card you rest the pointer on is read ahead.
- **Wherever a pack keeps its files**: a build names the address of each one, which is Modrinth, GitHub or CurseForge for most, and in an archive any address its author wrote.
- **The repositories of mod loaders and of libraries** a version needs: Fabric, Quilt, Legacy Fabric, Forge, NeoForge, LiteLoader, Maven Central, and GitHub for Cleanroom and lwjgl3ify.
- **BellSoft**, to download the Java a game needs, and **Adoptium** on GitHub where BellSoft cannot be reached. On Android, GitHub for the Java and the graphics libraries made for the phone.
- **The sites of pictures in a description**: a mod's or a pack's description shows the pictures its author embedded, from wherever they put them, and YouTube's image server for the preview of a video in it. A banner that is a video plays by itself.
- **The video sites you link to**, when you play a video. A file is fetched by the launcher, a page of YouTube, Vimeo or Dailymotion with yt-dlp: your own where you have one, with its settings, or one downloaded from GitHub the first time.
- **The Minecraft servers in a pack's list**, asked directly who is playing while their tiles are on screen, the way the game's own list asks them, a server on your local network included. No account goes with it.
- **An RSS or Atom feed** you set in the settings.
- **GitHub** for the pictures of the author and of the testers on the About page.

**What the mirror counts.** The request for a build of a mirror pack carries one word, `install` or `update`, and the mirror keeps a number for each pack, version and day. Nothing in it says who asked.

**What this list does not hold.** A game and its mods contact what they like, and so may a module you add. Offline mode stops the sign-ins, not the rest.

Each of those services has its own privacy policy, which applies to what you do there.

The launcher looks for nothing on your local network. A name only the local network could answer, one ending in `.local` or a single word, is answered by the launcher itself as your own computer, so no multicast lookup leaves it and macOS has nothing to ask permission for.

### The SMARTYcraft service

The launcher reaches SMARTYcraft through a service of the project, `smartycraft-api-bridge.hivens.dev`, so what you send to SMARTYcraft passes through it. Two things go past it: a game takes the skins of the players around from SMARTYcraft's own site, over plain http, and a server in a pack's list is asked at the address the list gives, which may be SMARTYcraft's own. Our commitment is that it only passes it on: nobody running it reads what you send, and nothing of yours is written down, logged or kept.

| What passes through                      | What the service does with it                                                                                                                                                                     |
|------------------------------------------|---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| your login and password                  | sends them on to SMARTYcraft in the same request, the password hashed the way SMARTYcraft demands, and drops both                                                                                 |
| a second-factor code                     | sends it on. The sign-in it unlocks waits in memory for at most five minutes and is gone after                                                                                                    |
| your session and the game's access token | builds them from SMARTYcraft's answer and hands them to the launcher without keeping them. The launcher sends the token back to ask whether the session stands, and it is dropped with the answer |
| a skin or a cape you put on              | sends it on and does not keep it                                                                                                                                                                  |
| the game joining a server                | forwards it as it is, unread                                                                                                                                                                      |
| the game's connection                    | reads its first packet to put the server's name and port back and copies the rest, which the game and the server encrypt between themselves                                                       |
| your IP address                          | sees it, as any server you connect to does, and does not log it                                                                                                                                   |

What of this can be checked, and what the checks do not prove, is on [the page about the service](../dev/bridge/).
