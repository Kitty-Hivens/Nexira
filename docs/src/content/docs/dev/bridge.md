---
title: Signing in, and the service behind it
description: What leaves your machine when you sign in to a SMARTYcraft account, what our service sees, what it keeps, and how to check which version of it is running.
---

SMARTYcraft's site, its sign-in and its game servers all answer on one address, and for part of the audience that address does not resolve. It answers normally from a server somewhere else. So there is a service of ours in between, and since it exists, the launcher stopped speaking that server's protocol itself and asks our service instead.

This page says what that costs you, because the honest version of it is not implied anywhere else. Its source is [`smartycraft-api-bridge`](https://github.com/Kitty-Hivens/smartycraft-api-bridge), and it is the only part of Nexira that receives anything of yours.

## What the launcher used to do, and no longer does

Signing in to that server is a ritual: a password hashed a particular way, a signature over a ten second time bucket, an encrypted session unwrapped into the token the game is handed, and a form of a dozen fields. The launcher performed all of it.

That form carried **your operating system, your Java version and the path your Java sits at**, which on a Linux install usually carries your own account name in it. It went upstream from your machine on every sign-in. It is gone. Not moved, gone: the launcher no longer builds it, no longer hashes a jar to identify itself, and no longer holds any of that server's wire format.

## What happens now

| What                                         | Where it goes                                           |
|----------------------------------------------|---------------------------------------------------------|
| signing in, and the second factor            | our service, which performs the ritual on your behalf   |
| the news, a player's standing, a skin upload | our service                                             |
| what the game asks at every join             | forwarded bytes, unread                                 |
| the client files and the official jar        | forwarded bytes, unread                                 |
| the game connection itself                   | one port per server, one field of the first packet read |

## What the service sees

**It receives your login and your password.** Signing in on somebody's behalf means exactly that, and there is no arrangement in which it does not. The password is hashed the way that server demands, sent on in the same request, and dropped.

What it does not do with it: it is not written anywhere, not logged, not cached, and not kept in memory past the call. There is no table of who is signed in. A restart of the service costs nobody their session, because there is no list anywhere to lose.

The one thing held between calls is a sign-in that asked for a code: the session that code unlocks waits in memory for five minutes against an opaque value, because that server answers the code call with a bare status and the session came with the demand. After that, nothing of yours is there.

The game half reads one field of one packet, puts the server's own name back into it, and copies every byte after that without inspection. The encryption the client and the server agree on afterwards is not something it could read if it wanted to. The forwarded half is an nginx forward with nothing of ours added: no forwarded-for header, no identity, no cookie, and no body parsed by anything.

## Why that can be checked rather than believed

A service that carries somebody's sign-in cannot ask to be taken on trust, so:

- the source is public, and the whole of it is five files of code and one nginx configuration
- every release is built by CI from a tagged commit and carries a signed provenance statement tying that binary to that commit, which `gh attestation verify` checks
- the release publishes the binary's SHA-256 beside it
- the machine serves what it is running at [`/.well-known/bridge`](https://smartycraft-api-bridge.hivens.dev/.well-known/bridge): the version, the hash of the running process's binary and the hashes of the installed unit and nginx files, so each can be compared with the published release without asking whoever runs the machine
- the install script fetches the binary and its configuration from the release and refuses any file whose hash does not match, so nothing between the tag and the running process is done by hand

What that does **not** cover, said plainly: the file at `/.well-known/bridge` is written by the machine, so a machine in the wrong hands can lie in it. It catches a stale deploy and an honest mistake, not a determined operator. The configuration hashes are of the files on disk: they show which nginx configuration was installed and accepted, not that nothing was changed by hand around it. And a release build is not bit for bit reproducible, so what ties the binary to the source is the attestation rather than a rebuild anyone can repeat.

The guarantee that needs no trust at all: the paths it carries are an allow list taken from the code that calls them. Anything not named answers 404.

## What is in the launcher now

One client of a surface of our own, under `/v1`: a sign-in, a code, a page of the news archive, a player's standing, and a picture. The provider that speaks it is `client-auth-smartycraft`, and it is the only part of the launcher that knows that server exists.

Two seams keep the rest of the launcher out of it, and they live beside the sign-in rather than in a shared API, because an API carries data and pure functions and never a thing with implementors:

- `AccountAppearances` answers **whether a cape is permitted**, where a skin is and where the cape worn now is. Which account may set one is that server's own rule, built on who leads a clan, and the word clan appears nowhere outside the provider that reads it. The capability crosses, the reason stays. The worn cape is apart from it: a cape set while leading a clan stays on the account after the player leaves, and the wardrobe shows it without offering to change it.
- `SkinUploader` answers **where an upload stands** and nothing about how to word it, so what a person reads is translated like everything else rather than arriving in English from a server.

## Reaching it

The service is at `smartycraft-api-bridge.hivens.dev`. The game servers keep their ports and change only their host:

```
skyblock.smartycraft.ru:25571  ->  smartycraft-api-bridge.hivens.dev:25571
```

Which servers it carries is a configuration file on the machine, so a server is added or moved without a release of anything.
