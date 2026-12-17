# client-auth-offline

Playing under a name alone, behind the contracts of [`client-auth`](../client-auth/README.md). It asks nobody and keeps nothing.

## Putting it into an assembly

**Neither Andromeda nor Mottie carries it.** To have it in an assembly of your own, make an `OfflineAuthProvider`, offer it as a `NameAuthProvider` and put it into `AuthProviderRegistry`. An assembly that leaves it out offers no playing under a name, and nothing else changes.

## What to know

- **The session has no token and is never kept.** The name is what the launcher remembers.
- **The uuid is the game's own.** It is derived from the name the way Minecraft does it, so worlds line up with other launchers.
- **A launch without a token does not need it.** A session of any provider is launched so where a pack did not prove itself.
