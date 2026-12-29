# authlib-redirect

For a sign-in provider whose service stands in for Mojang's sessions: the agent that points the game's authlib at the service, made of typed values and with its jar.

```kotlin
dependencies {
    implementation(project(":artifacts:authlib-redirect"))
}
```

```kotlin
override fun gameTerms() = GameTerms(
    jvmArgs = listOf("-Dminecraft.api.session.host=https://sessions.example", /* and the others */),
    agents = listOf(
        AuthlibRedirect(
            join = "https://sessions.example/join",
            hasJoined = "https://sessions.example/hasJoined",
            profile = "https://sessions.example/profile/",
            skinHost = "skins.example",
            skinDomains = listOf("skins.example"),
            unsignedTextures = true,
        ).agent(),
    ),
)
```

## What to know

- **An address you leave out stays Mojang's**, and no service stands in for yours. The token of the session goes to `join`, so name it.
- **The properties of the game are yours to set beside it.** From Minecraft 1.16.4 on authlib reads `minecraft.api.*.host`, all of them or none, and from 26.3 `minecraft.api.discovery.host`. The agent does what no property can.
- **Say `unsignedTextures` and `joinAnswersBody` only where they hold.** The first has the game take a skin with anybody's signature, and the second hides a join that failed on the way until the server refuses the player.
- **A build has the agent where one of its providers depends on this.** Nothing else brings it. A provider in a jar of its own puts these classes and the jar among them into that jar.
- **What the agent does and how its options are written** is in [`authlib-agent`](../authlib-agent/README.md).
