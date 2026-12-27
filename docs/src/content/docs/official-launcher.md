---
title: Nexira and the official launcher
description: What Nexira does differently from the official SMARTYcraft launcher, and what it lacks.
---

SMARTYcraft has a launcher of its own, and Nexira is made apart from it. Both sign you in, check the client's files, let you pick the optional mods, put a skin on, show the news and the balance, and start the game on the project's servers. This page is about the rest.

What is said about the official launcher was read in the code of its version 3.6.5, from May 2026. A newer one may do some of this differently.

## What you can play

|                    | Nexira                                                                                                               | The official launcher                                                                                   |
|--------------------|----------------------------------------------------------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------|
| Minecraft versions | from 1.6 to the newest, [fewer on arm64](../installation/#which-minecraft-versions)                                  | 1.7.10, 1.12.2, 1.16.5, 1.18.2 and 1.21.1, whichever the server runs                                    |
| Loaders            | Fabric, Quilt, Legacy Fabric, NeoForge, LiteLoader, Forge from 1.12.2 on, Cleanroom for 1.12.2, lwjgl3ify for 1.7.10 | Forge, and NeoForge on 1.21.1                                                                           |
| Packs              | the project's servers, Modrinth, the project's mirror, your own                                                      | the project's servers                                                                                   |
| Platforms          | Windows, Linux and macOS, x64 and arm64 (macOS on Apple Silicon alone), Android in beta                              | Windows. A jar for Linux too, where only 1.7.10 and 1.12.2 can run                                      |
| Java               | the one a version needs, downloaded for your platform                                                                | with 1.21.1 one that comes with the client, for Windows. For 1.7.10 and 1.12.2 the Java 8 you installed |

The five versions are written into the official launcher one by one, each with its own list of arguments, so another one needs a new launcher. 1.16.5, 1.18.2 and 1.21.1 are started as if the system were Windows 10, whatever it is, and the game then looks for the native libraries of Windows. By the code they are for Windows alone. We did not try them elsewhere.

## What leaves your machine

|                                      | Nexira                                                           | The official launcher                                                                                                                                                                 |
|--------------------------------------|------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| With a sign-in                       | the login and the password                                       | the login, an MD5 of the password, the MAC address, the system and its bitness, the version, bitness and path of Java, its class path, a hash of `rt.jar`, and a mark of your machine |
| Where a sign-in goes                 | to a service of this project over https, then on to SMARTYcraft  | to SMARTYcraft over https, and where that fails, by itself once more over plain http, then through its proxy                                                                          |
| The game's token at a join           | over an encrypted connection                                     | over plain http, where an open Wi-Fi or a provider can read it                                                                                                                        |
| What the launcher contacts by itself | several services, [all of them listed](../code-signing/#privacy) | SMARTYcraft alone                                                                                                                                                                     |

**The mark of your machine** is an MD5 of the MAC address, or a random number where there is none. It is written once, outside the launcher's own folder: `~/.config/gtk-1.0/.manifest2` on Linux, and on Windows a `.manifest2` under the `Default` user's `AppData` and a value under `SOFTWARE\JavaFx\Soft\Installer1` in the registry. Removing the launcher does not remove it.

**A service of ours stands between you and SMARTYcraft** where Nexira signs you in, and it does receive your login and password. It writes neither down, its source is open, and [its page](../dev/bridge/) says what it sees and how to check which version of it is running.

On Windows the official launcher tries, each time it starts, to switch on the firewall rule "Java(TM) Platform SE binary" for every network, public ones included. It works where the rule exists and the launcher runs as administrator. Nexira leaves the firewall alone.

## Around the game

Nexira has these and the official launcher does not:

- a point to go back to after an update of a pack, and your copy of a changed file kept beside the new one when a pack is repaired. The official launcher writes the server's file over yours, and its "download again" deletes the whole folder of a server, worlds included, without asking
- the worlds and servers of a pack with who is playing on them, its log with a search, and settings of memory and Java for that pack alone
- a home arranged by you, themes, wallpapers, a music player, and modules that add to all of it
- sign-ins of several services side by side, the one a pack needs being taken for it
- its source, under the GPL

The official launcher has these and Nexira does not:

- it takes you straight onto the chosen server when the game has started
- on 1.12.2 servers it can send your character back to the spawn
- it knows five crashes of its clients by a line of the report and offers a button for each, which switches resource packs off, changes a setting or opens the page of a driver
- it sends a crash report to the project's administrator when you press for it

## With a Minecraft licence

A SMARTYcraft account is needed for SMARTYcraft's servers and for nothing else. Any other pack plays as your own Microsoft account.

The launcher signs in to Microsoft as the application of Minecraft's own launcher, the way Modrinth App and others do, since Microsoft lets no application into Minecraft's services that it has not approved. You type a code on Microsoft's own page, and your password never reaches the launcher.
