# accounts-smartycraft-agent

The Java agent a game joins a server of SmartyCraft through. It is loaded into the game and never into the launcher: it sends the calls of an authlib that has no address to set to the bridge, and lets skins through that are not signed.

[`accounts-smartycraft`](../accounts-smartycraft/README.md) carries the jar among its resources and names it in `gameTerms`. Nothing else knows it.

## What to know

- **Java 8 bytecode and no dependency.** The oldest packs run on Java 8, and whatever the jar brought would be on the game's class path.
- **What it cannot rewrite it leaves as shipped**, and says so in the game's output.
- **`host=` in its options is where the calls go.**
