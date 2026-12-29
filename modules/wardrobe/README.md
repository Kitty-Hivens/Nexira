# wardrobe

Answers [`wardrobe-api`](../wardrobe-api/README.md): keeps the library of skins and capes, reads the game's own skins out of an installed client, finds players' skins and dresses the account that is playing. It draws nothing.

## Putting it into an assembly

Bring `WardrobeModule` in like any other compiled module. It depends on:

| Name               | Why                                                                                                                                                                        |
|--------------------|----------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `nexira.host.auth` | Required. What the account's service says of a player.                                                                                                                     |
| `nexira.accounts`  | Used where it is there. Without it the skins can be looked at and nobody can be dressed.                                                                                   |
| `WardrobeHost`     | Where the game's clients are. The standard skins are read out of them, and Steve and Alex are fetched from Mojang where there is no client yet. Without it there are none. |

## Where things are on disk

In the folder of the application, under the names earlier versions used: `skins/` is the library with its `library.json`, and `skin-cache/` is what can be fetched again.
