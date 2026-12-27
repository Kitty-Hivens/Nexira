---
title: Nexira and the official launcher
description: What Nexira does differently from the official SMARTYcraft launcher, and what it lacks.
---

SMARTYcraft has a launcher of its own, and Nexira is made apart from it. Both sign you in, check the client's files, let you pick the optional mods, put a skin on and start the game on the project's servers. This page is about the rest.

What is said about the official launcher was read in version 3.6.5 of it. A newer one may do some of this differently.

## What you can play

|                    | Nexira                                                                                  | The official launcher                       |
|--------------------|-----------------------------------------------------------------------------------------|---------------------------------------------|
| Minecraft versions | everything in Mojang's own list, complete from 1.6 on                                   | 1.7.10, 1.12.2, 1.16.5, 1.18.2 and 1.21.1   |
| Loaders            | Forge, NeoForge, Fabric, Quilt, Legacy Fabric, Cleanroom, LiteLoader, lwjgl3ify         | Forge, and NeoForge on 1.21.1               |
| Packs              | the project's servers, Modrinth, the project's mirror, a CurseForge archive, your own   | the project's servers                       |
| Platforms          | Windows, Linux and macOS, x64 and arm64 (macOS on Apple Silicon alone), Android in beta | a desktop, written for Windows first        |
| Java               | the one each version needs, downloaded for your platform                                | a client's own `javaw.exe`, or its own Java |

The five versions of the official launcher are written into it one by one, each with its own list of arguments, so another one needs a new launcher. The module path of 1.21.1 is joined with semicolons, which only Windows reads.

## What leaves your machine

|                          | Nexira                                | The official launcher                                                                                                                                        |
|--------------------------|---------------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------|
| With a sign-in           | the login and the password            | the login, a hash of the password, the MAC address, the system and its bitness, the version, bitness and path of Java, its class path and a hash of `rt.jar` |
| The game's token, a join | over an encrypted connection          | over plain http, so anyone on the same network can read it                                                                                                   |
| Where a sign-in goes     | to a service of this project, then on | to SMARTYcraft                                                                                                                                               |

The last line is the price of the other two. A service of ours stands between you and SMARTYcraft, and it does receive your login and password. It writes neither down, its source is open, and [its page](../dev/bridge/) says what it sees and how to check which version of it is running.

On Windows the official launcher also switches on the firewall rule named "Java(TM) Platform SE binary" each time it starts. Nexira leaves the firewall alone.

## Around the game

Nexira has these and the official launcher does not:

- an update that keeps your worlds, keys and settings, with a point to go back to
- the worlds and servers of a pack with who is playing on them, its log with a search, and settings of memory and Java for that pack alone
- a home arranged by you, themes, wallpapers, a music player, and modules that add to all of it
- sign-ins of several services side by side, the one a pack needs being taken for it
- its source, under the GPL

The official launcher has one thing Nexira does not: on a 1.12.2 server it can send your character back to the spawn.

## With a Minecraft licence

A SMARTYcraft account is needed for SMARTYcraft's servers and for nothing else. Any other pack plays as your own Microsoft account.

:::caution[Not open yet]
Microsoft lets only the launchers it has approved into Minecraft's services, and Nexira is not approved yet. Until it is, signing in with Microsoft stops at its last step, and a pack that needs a licence does not start.
:::
