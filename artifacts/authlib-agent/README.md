# authlib-agent

The Java agent that points a game's authlib at a service that stands in for Mojang's sessions. It is loaded into the game and never into the launcher. It moves the addresses of the calls and the hosts skins may come from, and lets through what the service answers differently.

It knows no service: everything of one comes in its options. A provider makes those with [`authlib-redirect`](../authlib-redirect/README.md), which has the jar inside, and depends on that rather than on this.

## The options

`key=value` pairs with commas between them. A value is percent-encoded: a comma in it is `%2C` and a percent sign `%25`, while `=`, `?`, `&` and `:` stand as they are.

| Option             | What it is                                                                                             |
|--------------------|--------------------------------------------------------------------------------------------------------|
| `join`             | The address a game says at that it joins a server.                                                     |
| `hasJoined`        | The address a server asks at whether a player did.                                                     |
| `profile`          | What the address of a player's profile starts with. The uuid is written right behind it.               |
| `skinHost`         | The one host skins are at, for authlib 7.0.63 to 9.                                                    |
| `skinDomain`       | A domain skins are on, for an authlib before that. Given twice for two, and there is no room for more. |
| `unsignedTextures` | `true` to show skins Mojang did not sign.                                                              |
| `joinAnswersBody`  | `true` to take a join that is answered with a body.                                                    |

## What to know

- **What no option names stays as shipped.** With no options at all nothing is changed, and the game's output has a line about it.
- **Java 8 bytecode and no dependency.** The oldest packs run on Java 8, and whatever the jar brought would be on the game's class path.
- **What it cannot rewrite it leaves as shipped**, and there is a line about that as well.
